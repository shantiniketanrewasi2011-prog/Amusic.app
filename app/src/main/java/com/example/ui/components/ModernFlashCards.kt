package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Swipe
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.model.Track
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.SyneFontFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue
import kotlin.math.roundToInt

private val NeonPurple = Color(0xFFD946EF)
private val NeonCyan = Color(0xFF22D3EE)

/**
 * Auto-moving 3D perspective coverflow music flash cards carousel for the Home spotlight.
 */
@Composable
fun AutoMovingMusicFlashDeck(
    tracks: List<Track>,
    currentTrackId: String?,
    isPlaying: Boolean,
    isWide: Boolean,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onToggleFavorite: (Track) -> Unit,
    modifier: Modifier = Modifier
) {
    if (tracks.isEmpty()) return
    val pagerState = rememberPagerState(pageCount = { tracks.size })

    LaunchedEffect(tracks.size, pagerState.isScrollInProgress) {
        if (tracks.size > 1 && !pagerState.isScrollInProgress) {
            while (true) {
                delay(4000L)
                if (!pagerState.isScrollInProgress && tracks.isNotEmpty()) {
                    val nextPage = (pagerState.currentPage + 1) % tracks.size
                    pagerState.animateScrollToPage(
                        page = nextPage,
                        animationSpec = tween(durationMillis = 700)
                    )
                }
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("auto_moving_flash_carousel"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        val cardHeight = if (isWide) 256.dp else 212.dp
        val horizontalPadding = if (isWide) 84.dp else 26.dp

        HorizontalPager(
            state = pagerState,
            contentPadding = PaddingValues(horizontal = horizontalPadding),
            pageSpacing = 14.dp,
            modifier = Modifier.fillMaxWidth()
        ) { page ->
            val track = tracks[page]
            val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction)
            val absOffset = pageOffset.absoluteValue.coerceIn(0f, 1f)
            val scale = 1f - (0.09f * absOffset)
            val active = track.id == currentTrackId

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(cardHeight)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        alpha = 1f - (0.30f * absOffset)
                        rotationY = -pageOffset * 8f
                    }
                    .clip(RoundedCornerShape(26.dp))
                    .border(
                        width = if (active || absOffset < 0.25f) 1.5.dp else 1.dp,
                        brush = Brush.linearGradient(
                            if (active) {
                                listOf(NeonPurple, NeonCyan)
                            } else {
                                listOf(
                                    Color.White.copy(alpha = 0.28f),
                                    NeonCyan.copy(alpha = 0.28f)
                                )
                            }
                        ),
                        shape = RoundedCornerShape(26.dp)
                    )
                    .clickable { onPlayTrack(track, tracks) }
                    .testTag("hero_card_${track.id}")
            ) {
                ArtworkImage(
                    artworkUrl = track.artworkUrl,
                    contentDescription = track.title,
                    modifier = Modifier.fillMaxSize(),
                    cornerRadius = 26.dp
                )

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color(0x4505040A),
                                    Color.Transparent,
                                    Color(0xEE080612)
                                )
                            )
                        )
                )

                // Top badges + Quick Favorite
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0x990B0816)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = NeonCyan,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = if (active && isPlaying) "NOW PLAYING · HD" else track.source.label,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color.White
                            )
                        }
                    }

                    IconButton(
                        onClick = { onToggleFavorite(track) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .background(Color(0x770B0816), CircleShape)
                            .testTag("flash_hero_fav_${track.id}")
                    ) {
                        Icon(
                            imageVector = if (track.isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                            contentDescription = "Favorite ${track.title}",
                            tint = if (track.isFavorite) NeonPurple else Color.White,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }

                // Bottom Glassmorphic Info Pill
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(14.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0x99120E20))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = track.title,
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = SyneFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (active && isPlaying) {
                                EqualizerBars(
                                    isPlaying = true,
                                    color = NeonCyan,
                                    modifier = Modifier.size(width = 20.dp, height = 14.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            Text(
                                text = track.artist,
                                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = OutfitFontFamily),
                                color = Color.White.copy(alpha = 0.85f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    Surface(
                        shape = CircleShape,
                        color = Color.White,
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (active && isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = "Play ${track.title}",
                                tint = Color(0xFF0A0812)
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Animated indicator pills
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            repeat(tracks.size) { index ->
                val selected = pagerState.currentPage == index
                val dotWidth by animateDpAsState(
                    targetValue = if (selected) 22.dp else 7.dp,
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                    label = "indicator_width"
                )
                Box(
                    modifier = Modifier
                        .height(6.dp)
                        .width(dotWidth)
                        .clip(CircleShape)
                        .background(
                            if (selected) {
                                Brush.horizontalGradient(listOf(NeonPurple, NeonCyan))
                            } else {
                                Brush.horizontalGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.outlineVariant,
                                        MaterialTheme.colorScheme.outlineVariant
                                    )
                                )
                            }
                        )
                )
            }
        }
    }
}

/**
 * Interactive 3D stacked moving music flash card deck (auto-cycles + flick/swipe left/right).
 */
@Composable
fun InteractiveSwipeFlashDeck(
    tracks: List<Track>,
    currentTrackId: String?,
    isPlaying: Boolean,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onToggleFavorite: (Track) -> Unit,
    modifier: Modifier = Modifier
) {
    if (tracks.isEmpty()) return

    var topIndex by remember(tracks) { mutableIntStateOf(0) }
    var autoMoveEnabled by remember { mutableStateOf(true) }
    val dragX = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()

    fun advanceCard(direction: Float = -1f) {
        if (tracks.size <= 1) return
        scope.launch {
            dragX.animateTo(direction * 900f, tween(durationMillis = 240))
            topIndex = (topIndex + 1) % tracks.size
            dragX.snapTo(0f)
        }
    }

    LaunchedEffect(autoMoveEnabled, tracks.size, topIndex) {
        if (autoMoveEnabled && tracks.size > 1) {
            delay(4600L)
            if (dragX.value == 0f) {
                advanceCard(-1f)
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .testTag("interactive_flash_deck"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.Swipe,
                    contentDescription = null,
                    tint = NeonCyan,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "MUSIC FLASH CARDS",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Swipe or tap any live card to play",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Surface(
                shape = CircleShape,
                color = if (autoMoveEnabled) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable { autoMoveEnabled = !autoMoveEnabled }
                    .testTag("flash_deck_auto_toggle")
            ) {
                Text(
                    text = if (autoMoveEnabled) "Auto-Moving" else "Paused",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (autoMoveEnabled) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(216.dp),
            contentAlignment = Alignment.TopCenter
        ) {
            val visibleCount = tracks.size.coerceAtMost(3)
            for (layer in (visibleCount - 1) downTo 0) {
                val itemIndex = (topIndex + layer) % tracks.size
                val cardTrack = tracks[itemIndex]
                val isTopCard = layer == 0
                val isCurrent = cardTrack.id == currentTrackId

                val layerScale = 1f - (layer * 0.05f)
                val layerOffsetY = (layer * 13).dp
                val layerRotation = when (layer) {
                    1 -> 2.2f
                    2 -> -2.0f
                    else -> (dragX.value / 34f).coerceIn(-16f, 16f)
                }

                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shadowElevation = (12 - layer * 3).dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(186.dp)
                        .offset {
                            if (isTopCard) {
                                IntOffset(dragX.value.roundToInt(), 0)
                            } else {
                                IntOffset(0, layerOffsetY.roundToPx())
                            }
                        }
                        .graphicsLayer {
                            scaleX = layerScale
                            scaleY = layerScale
                            rotationZ = layerRotation
                            alpha = 1f - (layer * 0.16f)
                        }
                        .border(
                            width = if (isTopCard) 1.5.dp else 1.dp,
                            brush = Brush.linearGradient(
                                if (isTopCard) listOf(NeonPurple, NeonCyan)
                                else listOf(Color.White.copy(alpha = 0.14f), Color.White.copy(alpha = 0.08f))
                            ),
                            shape = RoundedCornerShape(24.dp)
                        )
                        .then(
                            if (isTopCard) {
                                Modifier
                                    .pointerInput(cardTrack.id) {
                                        detectHorizontalDragGestures(
                                            onHorizontalDrag = { _, dragAmount ->
                                                scope.launch {
                                                    dragX.snapTo(dragX.value + dragAmount)
                                                }
                                            },
                                            onDragEnd = {
                                                if (dragX.value.absoluteValue > 140f) {
                                                    advanceCard(if (dragX.value > 0f) 1f else -1f)
                                                } else {
                                                    scope.launch {
                                                        dragX.animateTo(0f, spring(stiffness = Spring.StiffnessMedium))
                                                    }
                                                }
                                            },
                                            onDragCancel = {
                                                scope.launch { dragX.animateTo(0f) }
                                            }
                                        )
                                    }
                                    .clickable { onPlayTrack(cardTrack, tracks) }
                            } else {
                                Modifier
                            }
                        )
                        .testTag(if (isTopCard) "flash_deck_top_card" else "flash_deck_back_$layer")
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        ArtworkImage(
                            artworkUrl = cardTrack.artworkUrl,
                            contentDescription = cardTrack.title,
                            modifier = Modifier.fillMaxSize(),
                            cornerRadius = 24.dp
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(
                                            Color(0xEE080612),
                                            Color(0xAA0C091B),
                                            Color(0x55080612)
                                        )
                                    )
                                )
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ArtworkImage(
                                artworkUrl = cardTrack.artworkUrl,
                                contentDescription = cardTrack.title,
                                modifier = Modifier.size(116.dp),
                                cornerRadius = 18.dp
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.Center
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = NeonPurple.copy(alpha = 0.25f)
                                ) {
                                    Text(
                                        text = if (isCurrent && isPlaying) "PLAYING LIVE" else "FLASH #${itemIndex + 1}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = Color(0xFFF5D0FE),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = cardTrack.title,
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontFamily = SyneFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = Color.White,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = cardTrack.artist,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White.copy(alpha = 0.78f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = Color.White,
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .clickable { onPlayTrack(cardTrack, tracks) }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = if (isCurrent && isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                                contentDescription = "Play card",
                                                tint = Color(0xFF0A0812),
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = if (isCurrent && isPlaying) "Playing" else "Play",
                                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                                color = Color(0xFF0A0812)
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = { onToggleFavorite(cardTrack) },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            imageVector = if (cardTrack.isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                                            contentDescription = "Favorite card",
                                            tint = if (cardTrack.isFavorite) NeonPurple else Color.White
                                        )
                                    }
                                    IconButton(
                                        onClick = { advanceCard(-1f) },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("flash_deck_next_btn")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.SkipNext,
                                            contentDescription = "Next flash card",
                                            tint = NeonCyan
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
