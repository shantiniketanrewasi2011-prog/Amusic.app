package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.LyricLine
import com.example.ui.components.formatDurationMs
import com.example.ui.viewmodel.LyricsTranslationUiState
import com.example.ui.viewmodel.LyricsUiState
import kotlin.math.abs

private val translationLanguages = listOf("English", "Hindi", "Punjabi", "Spanish", "Urdu")

@Composable
fun LyricsPanel(
    lyricsState: LyricsUiState,
    translationState: LyricsTranslationUiState,
    positionMs: Long,
    durationMs: Long = 0L,
    onSeekTo: (Long) -> Unit,
    onRetryLyrics: () -> Unit,
    onTranslateLyrics: (String) -> Unit,
    onClearTranslation: () -> Unit,
    onShareLyricLine: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var showPlain by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp)
            .testTag("lyrics_panel")
    ) {
        when {
            lyricsState.isLoading -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Fetching synced lyrics…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            lyricsState.error != null -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Filled.Lyrics,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(40.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = lyricsState.error,
                            style = MaterialTheme.typography.bodyLarge,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        OutlinedButton(onClick = onRetryLyrics) {
                            Icon(Icons.Filled.Refresh, contentDescription = null)
                            Spacer(modifier = Modifier.size(6.dp))
                            Text("Retry")
                        }
                    }
                }
            }

            lyricsState.result?.isInstrumental == true -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Filled.MusicNote,
                            contentDescription = "Instrumental track",
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Instrumental Track",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "Sit back and enjoy the soundwave.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            lyricsState.result != null -> {
                val result = lyricsState.result
                val synced = result.syncedLines
                val plain = result.plainText

                if (synced.isEmpty() && plain.isNullOrBlank()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Filled.Lyrics,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(40.dp)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "No synced lyrics found for this track yet.",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            OutlinedButton(onClick = onRetryLyrics) {
                                Text("Check Again")
                            }
                        }
                    }
                } else {
                    // TinyFish AI Translate bar
                    val activeLanguage = when (translationState) {
                        is LyricsTranslationUiState.Streaming -> translationState.targetLanguage
                        is LyricsTranslationUiState.Success -> translationState.targetLanguage
                        else -> null
                    }
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
                    ) {
                        item {
                            AssistChip(
                                onClick = {
                                    if (activeLanguage != null) {
                                        onClearTranslation()
                                    } else {
                                        onTranslateLyrics("English")
                                    }
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (activeLanguage != null) Icons.Filled.Close else Icons.Filled.Translate,
                                        contentDescription = "Translate lyrics with TinyFish AI",
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = {
                                    Text(
                                        text = if (activeLanguage != null) "Original" else "AI Translate",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                modifier = Modifier.testTag("lyrics_translate_toggle")
                            )
                        }
                        items(translationLanguages) { lang ->
                            FilterChip(
                                selected = activeLanguage == lang,
                                onClick = {
                                    if (activeLanguage == lang) onClearTranslation() else onTranslateLyrics(lang)
                                },
                                label = { Text(lang, style = MaterialTheme.typography.labelSmall) },
                                shape = CircleShape,
                                modifier = Modifier.testTag("lyrics_lang_${lang.lowercase()}")
                            )
                        }
                    }

                    // Show streaming/translated lyrics when active
                    when (translationState) {
                        is LyricsTranslationUiState.Loading -> {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    CircularProgressIndicator()
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text(
                                        text = "TinyFish AI is translating lyrics…",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }

                        is LyricsTranslationUiState.Streaming -> {
                            TranslatedLyricsBody(
                                language = translationState.targetLanguage,
                                text = translationState.text,
                                isStreaming = true,
                                onClear = onClearTranslation
                            )
                        }

                        is LyricsTranslationUiState.Success -> {
                            TranslatedLyricsBody(
                                language = translationState.targetLanguage,
                                text = translationState.text,
                                isStreaming = false,
                                onClear = onClearTranslation
                            )
                        }

                        is LyricsTranslationUiState.Error -> {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = translationState.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = onClearTranslation,
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Close,
                                            contentDescription = "Dismiss translation error",
                                            tint = MaterialTheme.colorScheme.onErrorContainer
                                        )
                                    }
                                }
                            }
                            OriginalLyricsBody(
                                synced = synced,
                                plain = plain,
                                showPlain = showPlain,
                                onTogglePlain = { showPlain = !showPlain },
                                positionMs = positionMs,
                                durationMs = durationMs,
                                onSeekTo = onSeekTo,
                                onShareLyricLine = onShareLyricLine
                            )
                        }

                        LyricsTranslationUiState.Idle -> {
                            OriginalLyricsBody(
                                synced = synced,
                                plain = plain,
                                showPlain = showPlain,
                                onTogglePlain = { showPlain = !showPlain },
                                positionMs = positionMs,
                                durationMs = durationMs,
                                onSeekTo = onSeekTo,
                                onShareLyricLine = onShareLyricLine
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TranslatedLyricsBody(
    language: String,
    text: String,
    isStreaming: Boolean,
    onClear: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.8f),
        modifier = Modifier
            .fillMaxSize()
            .testTag("lyrics_translation_view")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (isStreaming) "TinyFish AI · Translating to $language…" else "TinyFish AI · $language Context",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(onClick = onClear)
                ) {
                    Text(
                        text = "Show Original",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Text(
                    text = text.ifBlank { "…" },
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontSize = 17.sp,
                        lineHeight = 28.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun OriginalLyricsBody(
    synced: List<LyricLine>,
    plain: String?,
    showPlain: Boolean,
    onTogglePlain: () -> Unit,
    positionMs: Long,
    durationMs: Long,
    onSeekTo: (Long) -> Unit,
    onShareLyricLine: ((String) -> Unit)?
) {
    // When only plain lyrics are available, build evenly paced line timestamps so lyrics move with the song
    val effectiveSynced = remember(synced, plain, durationMs) {
        if (synced.isNotEmpty()) {
            synced
        } else if (!plain.isNullOrBlank()) {
            val lines = plain.lines().map { it.trim() }.filter { it.isNotBlank() }
            if (lines.isEmpty()) emptyList()
            else {
                val safeDuration = durationMs.coerceAtLeast(lines.size * 3_500L)
                val introMs = (safeDuration * 0.04f).toLong().coerceAtMost(4_000L)
                val outroMarginMs = (safeDuration * 0.05f).toLong().coerceAtMost(5_000L)
                val span = (safeDuration - introMs - outroMarginMs).coerceAtLeast(lines.size * 1_500L)
                val step = span / lines.size.coerceAtLeast(1)
                lines.mapIndexed { idx, lineText ->
                    LyricLine(
                        timestampMs = introMs + idx * step,
                        text = lineText
                    )
                }
            }
        } else {
            emptyList()
        }
    }

    val isEstimatedSync = synced.isEmpty() && effectiveSynced.isNotEmpty()

    if (effectiveSynced.isNotEmpty()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.Center
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onTogglePlain)
            ) {
                Text(
                    text = when {
                        showPlain -> "Full Text · Tap for Live Sync"
                        isEstimatedSync -> "Auto Live Sync · Tap line to seek"
                        else -> "Live Sync · Tap line to seek"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
    }

    if (!showPlain && effectiveSynced.isNotEmpty()) {
        val activeIndex = remember(positionMs, effectiveSynced) {
            effectiveSynced.indexOfLast { it.timestampMs <= positionMs + 250L }.coerceAtLeast(0)
        }
        val listState = rememberLazyListState()

        LaunchedEffect(activeIndex) {
            listState.animateScrollToItem(
                index = (activeIndex - 1).coerceAtLeast(0)
            )
        }

        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.65f),
            modifier = Modifier.fillMaxSize()
        ) {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(vertical = 36.dp, horizontal = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                itemsIndexed(effectiveSynced) { idx, line ->
                    val isActive = idx == activeIndex
                    val distance = abs(idx - activeIndex)
                    val lineAlpha = when {
                        isActive -> 1f
                        distance == 1 -> 0.56f
                        distance == 2 -> 0.30f
                        else -> 0.14f
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                if (isActive) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                                else Color.Transparent
                            )
                            .clickable { onSeekTo(line.timestampMs) }
                            .padding(horizontal = 14.dp, vertical = if (isActive) 12.dp else 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = line.text,
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontSize = if (isActive) 21.sp else 16.sp,
                                fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.Medium,
                                lineHeight = if (isActive) 29.sp else 24.sp
                            ),
                            color = if (isActive) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = lineAlpha)
                            },
                            modifier = Modifier.weight(1f)
                        )
                        if (isActive) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = formatDurationMs(line.timestampMs),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (onShareLyricLine != null && line.text.isNotBlank()) {
                                IconButton(
                                    onClick = { onShareLyricLine(line.text) },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("lyrics_share_line_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Share,
                                        contentDescription = "Share lyric quote",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    } else if (!plain.isNullOrBlank()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(vertical = 12.dp, horizontal = 8.dp)
        ) {
            if (onShareLyricLine != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    AssistChip(
                        onClick = {
                            val snippet = plain.lines().filter { it.isNotBlank() }.take(4).joinToString(" / ")
                            if (snippet.isNotBlank()) onShareLyricLine(snippet)
                        },
                        leadingIcon = {
                            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text("Share Quote", style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }
            Text(
                text = plain,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontSize = 17.sp,
                    lineHeight = 28.sp
                ),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
