package com.example.player

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.data.local.PreferencesRepository
import com.example.data.remote.JioSaavnHelper
import com.example.data.repository.MusicRepository
import com.example.model.AudioFormatDiagnostics
import com.example.model.EqualizerPreset
import com.example.model.HdAudioConfig
import com.example.model.PlayerContentMode
import com.example.model.RepeatModeOption
import com.example.model.SavedPlaybackSession
import com.example.model.SleepTimerOption
import com.example.model.Track
import com.example.model.TrackSource
import com.example.model.deduplicateTracksBySongKey
import com.example.model.normalizeSongKey
import com.example.model.normalizeTrackKey
import com.example.model.titlesLooselyMatch
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

data class PlayerUiState(
    val currentTrack: Track? = null,
    val queue: List<Track> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatModeOption = RepeatModeOption.OFF,
    val playbackSpeed: Float = 1.0f,
    val playbackPitch: Float = 1.0f,
    val contentMode: PlayerContentMode = PlayerContentMode.SONG,
    val activeYouTubeVideoId: String? = null,
    val videoCandidates: List<String> = emptyList(),
    val activeVideoUrl: String? = null,
    val isLoadingVideo: Boolean = false,
    val sleepTimerRemainingSec: Int = 0,
    val activeSleepTimer: SleepTimerOption = SleepTimerOption.OFF,
    val isSparkingFlow: Boolean = false,
    val flowVibeLabel: String = "Auto Match",
    val autoCreateQueueEnabled: Boolean = true,
    val isAutoQueueing: Boolean = false,
    val errorMessage: String? = null
)

class PlaybackController(
    private val context: Context,
    private val repository: MusicRepository,
    private val preferences: PreferencesRepository
) {
    private val controllerExceptionHandler = CoroutineExceptionHandler { _, throwable ->
        _state.update {
            it.copy(
                isBuffering = false,
                errorMessage = throwable.localizedMessage ?: "Playback action interrupted"
            )
        }
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + controllerExceptionHandler)

    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    private val _positionMs = MutableStateFlow(0L)
    val positionMs: StateFlow<Long> = _positionMs.asStateFlow()

    val activeEqualizerPreset: StateFlow<EqualizerPreset> = PlaybackService.activePreset
    val hdAudioConfig: StateFlow<HdAudioConfig> = PlaybackService.hdConfig
    val audioDiagnostics: StateFlow<AudioFormatDiagnostics> = PlaybackService.audioDiagnostics

    private val connectMutex = Mutex()
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var playJob: Job? = null
    private var autoQueueJob: Job? = null
    private var videoLookupJob: Job? = null
    private var positionTickerJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var saveSessionJob: Job? = null
    private var lastRecordedTrackId: String? = null
    private var lastSavedPositionMs: Long = -1L
    private var autoSkipOnError: Boolean = true
    private var autoCreateQueue: Boolean = true
    private var sleepFadeOutEnabled: Boolean = true
    private var consecutiveErrorCount: Int = 0
    private val initialStateReady = CompletableDeferred<Unit>()
    private val retriedFallbackTrackIds = mutableSetOf<String>()

    @Volatile
    private var navSnapshot: SavedPlaybackSession = SavedPlaybackSession()

    var onRepeatModePersisted: ((RepeatModeOption) -> Unit)? = null
    var aiAutoQueueProvider: (suspend (seedTrack: Track, currentQueue: List<Track>, vibeLabel: String) -> Pair<String?, List<Track>>)? = null

    fun getPlayer(): Player? = mediaController

    private val controllerListener = object : MediaController.Listener {
        override fun onDisconnected(controller: MediaController) {
            if (mediaController === controller) {
                mediaController = null
            }
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update { it.copy(isPlaying = isPlaying) }
            if (isPlaying) {
                startPositionTicker()
            } else {
                positionTickerJob?.cancel()
                syncProgressFromPlayer()
                scheduleSessionSave()
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val buffering = playbackState == Player.STATE_BUFFERING
            _state.update { it.copy(isBuffering = buffering) }
            when (playbackState) {
                Player.STATE_READY -> {
                    consecutiveErrorCount = 0
                    syncProgressFromPlayer()
                    recordCurrentTrackIfNeeded()
                }
                Player.STATE_ENDED -> {
                    val controller = mediaController ?: return
                    if (_state.value.repeatMode == RepeatModeOption.OFF && autoCreateQueue) {
                        val current = _state.value.currentTrack ?: return
                        if (controller.hasNextMediaItem()) {
                            controller.seekToNextMediaItem()
                            controller.play()
                        } else {
                            autoExtendAndAdvanceIfEnded(current)
                        }
                    }
                }
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val controller = mediaController ?: return
            val idx = controller.currentMediaItemIndex
            val queue = _state.value.queue
            val matchedTrack = queue.getOrNull(idx)
            _positionMs.value = controller.currentPosition.coerceAtLeast(0L)
            _state.update {
                it.copy(
                    currentIndex = idx,
                    currentTrack = matchedTrack ?: it.currentTrack,
                    durationMs = controller.duration.takeIf { d -> d > 0 }
                        ?: ((matchedTrack?.durationSec ?: 0L) * 1000L),
                    activeYouTubeVideoId = matchedTrack?.youtubeVideoId,
                    activeVideoUrl = matchedTrack?.videoUrl,
                    errorMessage = null
                )
            }
            recordCurrentTrackIfNeeded()
            scheduleSessionSave()
            if (_state.value.contentMode == PlayerContentMode.VIDEO) {
                resolveYouTubeForCurrentTrack()
            }
            if (matchedTrack != null &&
                autoCreateQueue &&
                _state.value.repeatMode == RepeatModeOption.OFF &&
                idx >= queue.lastIndex - 5 &&
                !_state.value.isAutoQueueing
            ) {
                autoAppendRelatedTracks(matchedTrack)
            }
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            _state.update { it.copy(shuffleEnabled = shuffleModeEnabled) }
            scheduleSessionSave()
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            val option = repeatMode.toRepeatOption()
            if (_state.value.repeatMode != option) {
                _state.update { it.copy(repeatMode = option) }
                onRepeatModePersisted?.invoke(option)
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            val controller = mediaController
            val currentIdx = controller?.currentMediaItemIndex ?: _state.value.currentIndex
            val failingTrack = _state.value.queue.getOrNull(currentIdx) ?: _state.value.currentTrack

            if (failingTrack != null &&
                failingTrack.localPath.isNullOrBlank() &&
                failingTrack.id !in retriedFallbackTrackIds
            ) {
                val fallbackUrl = JioSaavnHelper.buildFallbackStreamUrl(failingTrack.streamUrl)
                if (fallbackUrl != null && controller != null && currentIdx in _state.value.queue.indices) {
                    retriedFallbackTrackIds.add(failingTrack.id)
                    val patched = failingTrack.copy(streamUrl = fallbackUrl)
                    val updatedQueue = _state.value.queue.toMutableList().apply { set(currentIdx, patched) }
                    _state.update {
                        it.copy(
                            currentTrack = if (it.currentTrack?.id == patched.id) patched else it.currentTrack,
                            queue = updatedQueue,
                            isBuffering = true,
                            errorMessage = null
                        )
                    }
                    controller.replaceMediaItem(currentIdx, patched.toMediaItem())
                    controller.prepare()
                    controller.play()
                    return
                }
            }

            consecutiveErrorCount++
            if (autoSkipOnError && consecutiveErrorCount <= 3 && controller != null && controller.hasNextMediaItem()) {
                _state.update { it.copy(isBuffering = true, errorMessage = null) }
                controller.seekToNextMediaItem()
                controller.prepare()
                controller.play()
            } else {
                val msg = "Stream unavailable (${error.errorCodeName.lowercase().replace('_', ' ')})."
                _state.update { it.copy(isBuffering = false, isPlaying = false, errorMessage = msg) }
            }
        }
    }

    init {
        scope.launch {
            try {
                val settings = preferences.getSettingsOnce()
                PlaybackService.applyHdAudioConfig(settings.hdAudioConfig)
                JioSaavnHelper.preferredQualityTier = settings.audioQuality
                autoSkipOnError = settings.autoSkipOnError
                autoCreateQueue = settings.autoCreateQueue
                sleepFadeOutEnabled = settings.sleepTimerFadeOut
                restoreSavedSessionToMemory(settings)
            } finally {
                if (!initialStateReady.isCompleted) {
                    initialStateReady.complete(Unit)
                }
            }
            if (PlaybackService.isSessionActive) {
                ensureController()
            }
        }
    }

    private suspend fun ensureController(syncPendingQueue: Boolean = true): MediaController? {
        initialStateReady.await()
        val existing = mediaController
        if (existing != null && existing.isConnected) {
            return existing
        }
        return connectMutex.withLock {
            val recheck = mediaController
            if (recheck != null && recheck.isConnected) {
                return@withLock recheck
            }
            val connected = withTimeoutOrNull(4_500L) {
                runCatching {
                    val deferred = CompletableDeferred<MediaController?>()
                    val sessionToken = SessionToken(context, ComponentName(context, PlaybackService::class.java))
                    val future = MediaController.Builder(context, sessionToken)
                        .setListener(controllerListener)
                        .buildAsync()
                    controllerFuture = future
                    future.addListener(
                        {
                            runCatching {
                                val controller = future.get()
                                mediaController = controller
                                controller.removeListener(playerListener)
                                controller.addListener(playerListener)
                                controller.playbackParameters = PlaybackParameters(
                                    _state.value.playbackSpeed,
                                    _state.value.playbackPitch
                                )
                                controller.repeatMode = _state.value.repeatMode.toPlayerRepeatMode()
                                deferred.complete(controller)
                            }.onFailure {
                                deferred.complete(null)
                            }
                        },
                        MoreExecutors.directExecutor()
                    )
                    deferred.await()
                }.getOrNull()
            }
            if (connected != null) {
                runCatching { syncOrRestoreController(connected, syncPendingQueue) }
            }
            connected
        }
    }

    private suspend fun restoreSavedSessionToMemory(settings: com.example.data.local.AmusicSettings) {
        val saved = preferences.getSavedSessionOnce()
        navSnapshot = saved

        if (!settings.resumeLastSession || saved.queue.isEmpty()) {
            _state.update { it.copy(repeatMode = settings.repeatMode) }
            return
        }

        val offlineMap = repository.resolveOfflinePathsMap()
        val resolvedQueue = saved.queue.map { item ->
            val offlinePath = offlineMap[item.id]
            if (offlinePath != null) item.copy(localPath = offlinePath) else item
        }.filter { it.hasPlayableUri() }
        if (resolvedQueue.isEmpty()) return

        val safeIndex = saved.currentIndex.coerceIn(0, resolvedQueue.lastIndex)
        val active = resolvedQueue[safeIndex]
        val restoredMode = runCatching { PlayerContentMode.valueOf(saved.contentModeName) }
            .getOrDefault(PlayerContentMode.SONG)
            .let { if (it == PlayerContentMode.VIDEO) PlayerContentMode.SONG else it }
        val safePos = saved.positionMs.coerceAtLeast(0L)

        _positionMs.value = safePos
        _state.update {
            it.copy(
                currentTrack = active,
                queue = resolvedQueue,
                currentIndex = safeIndex,
                isPlaying = false,
                isBuffering = false,
                durationMs = (active.durationSec * 1000L).coerceAtLeast(safePos),
                shuffleEnabled = saved.shuffleEnabled,
                repeatMode = settings.repeatMode,
                contentMode = restoredMode,
                activeYouTubeVideoId = active.youtubeVideoId,
                activeVideoUrl = active.videoUrl
            )
        }
    }

    private suspend fun syncOrRestoreController(controller: MediaController, syncPendingQueue: Boolean) {
        if (controller.mediaItemCount > 0 && controller.currentMediaItem != null) {
            // PlaybackService is already running in background — sync UI seamlessly without interrupting audio
            val saved = preferences.getSavedSessionOnce()
            val liveIndex = controller.currentMediaItemIndex.coerceAtLeast(0)
            val reconstructedQueue = if (saved.queue.size == controller.mediaItemCount) {
                saved.queue
            } else {
                (0 until controller.mediaItemCount).map { i ->
                    val item = controller.getMediaItemAt(i)
                    val matched = saved.queue.firstOrNull { it.id == item.mediaId }
                    matched ?: Track(
                        id = item.mediaId.ifBlank { "media_$i" },
                        title = item.mediaMetadata.title?.toString().orEmpty().ifBlank { "Now Playing" },
                        artist = item.mediaMetadata.artist?.toString().orEmpty().ifBlank { "Arythm" },
                        album = item.mediaMetadata.albumTitle?.toString().orEmpty(),
                        artworkUrl = item.mediaMetadata.artworkUri?.toString(),
                        streamUrl = item.localConfiguration?.uri?.toString().orEmpty(),
                        source = TrackSource.SAAVN
                    )
                }
            }
            val active = reconstructedQueue.getOrNull(liveIndex)
            _positionMs.value = controller.currentPosition.coerceAtLeast(0L)
            _state.update {
                it.copy(
                    currentTrack = active,
                    queue = reconstructedQueue,
                    currentIndex = liveIndex,
                    isPlaying = controller.isPlaying,
                    durationMs = controller.duration.takeIf { d -> d > 0L }
                        ?: ((active?.durationSec ?: 0L) * 1000L),
                    shuffleEnabled = controller.shuffleModeEnabled,
                    repeatMode = controller.repeatMode.toRepeatOption()
                )
            }
            if (controller.isPlaying) {
                startPositionTicker()
            }
            return
        }

        if (!syncPendingQueue) return

        // Push restored in-memory queue into newly started PlaybackService ready to play
        val currentState = _state.value
        if (currentState.queue.isNotEmpty()) {
            val safeIndex = currentState.currentIndex.coerceIn(0, currentState.queue.lastIndex)
            val safePos = _positionMs.value.coerceAtLeast(0L)
            runCatching {
                controller.repeatMode = currentState.repeatMode.toPlayerRepeatMode()
                controller.shuffleModeEnabled = currentState.shuffleEnabled
                controller.playbackParameters = PlaybackParameters(
                    currentState.playbackSpeed,
                    currentState.playbackPitch
                )
                controller.setMediaItems(currentState.queue.map { it.toMediaItem() }, safeIndex, safePos)
                controller.prepare()
                controller.pause()
            }
        }
    }

    fun setAutoSkipOnError(enabled: Boolean) {
        autoSkipOnError = enabled
    }

    fun setAutoCreateQueue(enabled: Boolean) {
        autoCreateQueue = enabled
        _state.update { it.copy(autoCreateQueueEnabled = enabled) }
    }

    fun setSleepFadeOutEnabled(enabled: Boolean) {
        sleepFadeOutEnabled = enabled
    }

    fun setRepeatMode(option: RepeatModeOption) {
        _state.update { it.copy(repeatMode = option) }
        val targetMode = option.toPlayerRepeatMode()
        mediaController?.let { controller ->
            if (controller.repeatMode != targetMode) {
                controller.repeatMode = targetMode
            }
        }
    }

    fun applyHdAudioConfig(config: HdAudioConfig) {
        PlaybackService.applyHdAudioConfig(config)
    }

    fun playTrack(
        track: Track,
        queue: List<Track> = listOf(track),
        skipInitialAutoAppend: Boolean = false
    ) {
        playJob?.cancel()
        autoQueueJob?.cancel()
        videoLookupJob?.cancel()
        consecutiveErrorCount = 0
        retriedFallbackTrackIds.clear()

        playJob = scope.launch {
            val baseQueue = queue.filter { it.hasPlayableUri() }
            val normalizedQueue = when {
                baseQueue.any { it.id == track.id } -> baseQueue
                track.hasPlayableUri() -> listOf(track) + baseQueue
                baseQueue.isNotEmpty() -> baseQueue
                else -> {
                    _state.update { it.copy(isBuffering = false, errorMessage = "No playable stream URL for this track.") }
                    return@launch
                }
            }
            val startIndex = normalizedQueue.indexOfFirst { it.id == track.id }.coerceAtLeast(0)

            val offlineMap = repository.resolveOfflinePathsMap()
            val resolvedQueue = normalizedQueue.map { item ->
                val offlinePath = offlineMap[item.id]
                if (offlinePath != null) item.copy(localPath = offlinePath) else item
            }
            val activeTrack = resolvedQueue.getOrNull(startIndex) ?: return@launch

            _positionMs.value = 0L
            _state.update {
                it.copy(
                    currentTrack = activeTrack,
                    queue = resolvedQueue,
                    currentIndex = startIndex,
                    isBuffering = _state.value.contentMode != PlayerContentMode.VIDEO,
                    durationMs = activeTrack.durationSec * 1000L,
                    activeYouTubeVideoId = activeTrack.youtubeVideoId,
                    activeVideoUrl = activeTrack.videoUrl,
                    errorMessage = null
                )
            }

            val controller = ensureController(syncPendingQueue = false) ?: return@launch
            val mediaItems = resolvedQueue.map { it.toMediaItem() }
            controller.volume = 1.0f
            controller.repeatMode = _state.value.repeatMode.toPlayerRepeatMode()
            controller.setMediaItems(mediaItems, startIndex, 0L)
            controller.prepare()
            controller.play()
            if (_state.value.contentMode == PlayerContentMode.VIDEO) {
                resolveYouTubeForCurrentTrack()
            }
            scheduleSessionSave()

            if (autoCreateQueue && !skipInitialAutoAppend && resolvedQueue.size - startIndex <= 6) {
                autoAppendRelatedTracks(activeTrack)
            }
        }
    }

    fun extendQueueWithAiNow() {
        val current = _state.value.currentTrack ?: return
        autoAppendRelatedTracks(current)
    }

    private fun autoAppendRelatedTracks(seedTrack: Track) {
        autoQueueJob?.cancel()
        autoQueueJob = scope.launch {
            _state.update { it.copy(isAutoQueueing = true) }
            try {
                val currentQueue = _state.value.queue
                val existingIds = currentQueue.map { it.id }.toSet()
                val aiResult = aiAutoQueueProvider?.let { provider ->
                    runCatching {
                        provider.invoke(seedTrack, currentQueue, _state.value.flowVibeLabel)
                    }.getOrNull()
                }
                val detectedVibe = aiResult?.first?.takeIf { it.isNotBlank() }
                val related = aiResult?.second?.takeIf { it.isNotEmpty() }
                    ?: repository.fetchRelatedTracks(seedTrack, excludeIds = existingIds, limit = 24)
                if (related.isEmpty()) return@launch
                val currentActiveId = _state.value.currentTrack?.id ?: return@launch
                if (currentActiveId != seedTrack.id && _state.value.queue.none { it.id == seedTrack.id }) {
                    return@launch
                }

                val latestQueue = _state.value.queue
                val latestIds = latestQueue.map { it.id }.toSet()
                val latestKeys = latestQueue.map { normalizeTrackKey(it) }.filter { it.isNotEmpty() }.toSet()
                val latestTitles = latestQueue.map { it.title }
                val offlineMap = repository.resolveOfflinePathsMap()
                val fresh = deduplicateTracksBySongKey(
                    tracks = related,
                    extraExcludedIds = latestIds,
                    extraExcludedKeys = latestKeys,
                    extraExcludedTitles = latestTitles
                ).map { item ->
                    val offlinePath = offlineMap[item.id]
                    if (offlinePath != null) item.copy(localPath = offlinePath) else item
                }
                if (fresh.isEmpty()) return@launch

                val controller = ensureController() ?: return@launch
                _state.update {
                    it.copy(
                        queue = it.queue + fresh,
                        flowVibeLabel = detectedVibe ?: it.flowVibeLabel
                    )
                }
                controller.addMediaItems(fresh.map { it.toMediaItem() })
                scheduleSessionSave()
            } finally {
                _state.update { it.copy(isAutoQueueing = false) }
            }
        }
    }

    private fun autoExtendAndAdvanceIfEnded(seedTrack: Track) {
        autoQueueJob?.cancel()
        autoQueueJob = scope.launch {
            _state.update { it.copy(isAutoQueueing = true) }
            try {
                val currentQueue = _state.value.queue
                val existingIds = currentQueue.map { it.id }.toSet()
                val existingKeys = currentQueue.map { normalizeTrackKey(it) }.filter { it.isNotEmpty() }.toSet()
                val existingTitles = currentQueue.map { it.title }
                val aiResult = aiAutoQueueProvider?.let { provider ->
                    runCatching {
                        provider.invoke(seedTrack, currentQueue, _state.value.flowVibeLabel)
                    }.getOrNull()
                }
                val detectedVibe = aiResult?.first?.takeIf { it.isNotBlank() }
                val related = aiResult?.second?.takeIf { it.isNotEmpty() }
                    ?: repository.fetchRelatedTracks(seedTrack, excludeIds = existingIds, limit = 24)
                if (related.isEmpty()) return@launch
                val offlineMap = repository.resolveOfflinePathsMap()
                val fresh = deduplicateTracksBySongKey(
                    tracks = related,
                    extraExcludedIds = existingIds,
                    extraExcludedKeys = existingKeys,
                    extraExcludedTitles = existingTitles
                ).map { item ->
                    val offlinePath = offlineMap[item.id]
                    if (offlinePath != null) item.copy(localPath = offlinePath) else item
                }
                if (fresh.isEmpty()) return@launch

                val controller = ensureController() ?: return@launch
                val nextIdx = _state.value.queue.size
                _state.update {
                    it.copy(
                        queue = it.queue + fresh,
                        flowVibeLabel = detectedVibe ?: it.flowVibeLabel
                    )
                }
                controller.addMediaItems(fresh.map { it.toMediaItem() })
                if (nextIdx < controller.mediaItemCount) {
                    controller.seekToDefaultPosition(nextIdx)
                    controller.prepare()
                    controller.play()
                }
                scheduleSessionSave()
            } finally {
                _state.update { it.copy(isAutoQueueing = false) }
            }
        }
    }

    fun setContentMode(mode: PlayerContentMode) {
        val prevMode = _state.value.contentMode
        _state.update { it.copy(contentMode = mode) }
        scheduleSessionSave()
        if (mode == PlayerContentMode.VIDEO && prevMode != PlayerContentMode.VIDEO) {
            // Keep app ExoPlayer audio playing in sync with muted video stage
            resolveYouTubeForCurrentTrack()
            scope.launch {
                val controller = ensureController() ?: return@launch
                if (_state.value.currentTrack != null && !controller.isPlaying) {
                    if (controller.playbackState == Player.STATE_IDLE) {
                        controller.prepare()
                    }
                    controller.play()
                }
            }
        } else if (mode != PlayerContentMode.VIDEO && prevMode == PlayerContentMode.VIDEO) {
            videoLookupJob?.cancel()
            _state.update { it.copy(isLoadingVideo = false) }
        }
    }

    fun setFlowState(sparking: Boolean, vibeLabel: String = _state.value.flowVibeLabel) {
        _state.update { it.copy(isSparkingFlow = sparking, flowVibeLabel = vibeLabel) }
    }

    fun refreshYouTubeVideo() {
        resolveYouTubeForCurrentTrack(forceRefresh = true)
    }

    fun tryNextVideoCandidate(): Boolean {
        val currentId = _state.value.activeYouTubeVideoId
        val candidates = _state.value.videoCandidates
        val idx = candidates.indexOf(currentId)
        val nextId = if (idx >= 0 && idx + 1 < candidates.size) candidates[idx + 1] else null
        return if (nextId != null) {
            _state.update { it.copy(activeYouTubeVideoId = nextId) }
            true
        } else {
            false
        }
    }

    private fun resolveYouTubeForCurrentTrack(forceRefresh: Boolean = false) {
        val track = _state.value.currentTrack ?: return
        val hasExistingYt = !track.youtubeVideoId.isNullOrBlank()
        val hasExistingDirect = !track.videoUrl.isNullOrBlank()
        if (!forceRefresh && (hasExistingYt || hasExistingDirect)) {
            val existingCandidates = if (!track.youtubeVideoId.isNullOrBlank()) {
                _state.value.videoCandidates.ifEmpty { listOf(track.youtubeVideoId) }
            } else {
                _state.value.videoCandidates
            }
            _state.update {
                it.copy(
                    activeYouTubeVideoId = track.youtubeVideoId,
                    videoCandidates = existingCandidates,
                    activeVideoUrl = track.videoUrl,
                    isLoadingVideo = false
                )
            }
            return
        }
        videoLookupJob?.cancel()
        videoLookupJob = scope.launch {
            _state.update { it.copy(isLoadingVideo = true) }
            val (candidates, directUrl) = withContext(Dispatchers.IO) {
                coroutineScope {
                    val ytDeferred = async { runCatching { repository.findCandidateVideoIds(track) }.getOrDefault(emptyList()) }
                    val mvDeferred = async { runCatching { repository.findMusicVideoUrl(track) }.getOrNull() }
                    ytDeferred.await() to mvDeferred.await()
                }
            }
            val ytId = candidates.firstOrNull()
            val resolvedDirectUrl = directUrl ?: track.videoUrl
            if (_state.value.currentTrack?.id == track.id) {
                val updatedTrack = track.copy(
                    youtubeVideoId = ytId ?: track.youtubeVideoId,
                    videoUrl = resolvedDirectUrl
                )
                val updatedQueue = _state.value.queue.map { if (it.id == track.id) updatedTrack else it }
                _state.update {
                    it.copy(
                        currentTrack = updatedTrack,
                        queue = updatedQueue,
                        activeYouTubeVideoId = ytId,
                        videoCandidates = candidates,
                        activeVideoUrl = resolvedDirectUrl,
                        isLoadingVideo = false
                    )
                }
            }
        }
    }

    fun replaceUpcomingQueue(newTracks: List<Track>) {
        if (newTracks.isEmpty()) return
        scope.launch {
            val current = _state.value.currentTrack
            val currentIdx = _state.value.currentIndex.coerceAtLeast(0)
            val keptPrefix = if (current != null && _state.value.queue.isNotEmpty()) {
                _state.value.queue.take((currentIdx + 1).coerceAtMost(_state.value.queue.size))
            } else {
                listOfNotNull(current)
            }
            val excludedIds = keptPrefix.map { it.id }.toSet()
            val excludedKeys = keptPrefix.map { normalizeTrackKey(it) }.filter { it.isNotEmpty() }.toSet()
            val excludedTitles = keptPrefix.map { it.title }
            val dedupedUpcoming = deduplicateTracksBySongKey(
                tracks = newTracks,
                extraExcludedIds = excludedIds,
                extraExcludedKeys = excludedKeys,
                extraExcludedTitles = excludedTitles
            )
            if (current != null && dedupedUpcoming.isEmpty()) return@launch

            val controller = ensureController() ?: return@launch
            if (current != null) {
                val count = controller.mediaItemCount
                val liveIdx = controller.currentMediaItemIndex.coerceAtLeast(0)
                if (liveIdx + 1 < count) {
                    controller.removeMediaItems(liveIdx + 1, count)
                }
                val offlineMap = repository.resolveOfflinePathsMap()
                val resolvedUpcoming = dedupedUpcoming.map { item ->
                    val offlinePath = offlineMap[item.id]
                    if (offlinePath != null) item.copy(localPath = offlinePath) else item
                }
                controller.addMediaItems(resolvedUpcoming.map { it.toMediaItem() })
                _state.update {
                    it.copy(
                        queue = keptPrefix + resolvedUpcoming,
                        currentIndex = keptPrefix.lastIndex.coerceAtLeast(0)
                    )
                }
                scheduleSessionSave()
            } else {
                val unique = deduplicateTracksBySongKey(newTracks)
                if (unique.isNotEmpty()) playTrack(unique.first(), unique)
            }
        }
    }

    fun addToQueue(track: Track) {
        scope.launch {
            val currentQueue = _state.value.queue
            if (currentQueue.isEmpty()) {
                playTrack(track, listOf(track))
                return@launch
            }
            val activeFrom = _state.value.currentIndex.coerceAtLeast(0).coerceAtMost(currentQueue.lastIndex)
            val trackKey = normalizeTrackKey(track).ifBlank { normalizeSongKey(track.title) }
            val alreadyQueued = currentQueue.drop(activeFrom).any {
                it.id == track.id ||
                    (trackKey.isNotEmpty() && normalizeTrackKey(it) == trackKey) ||
                    titlesLooselyMatch(it.title, track.title)
            }
            if (alreadyQueued) return@launch

            val controller = ensureController()
            val offlinePath = repository.resolveOfflinePath(track.id)
            val resolved = if (offlinePath != null) track.copy(localPath = offlinePath) else track
            _state.update { it.copy(queue = it.queue + resolved) }
            controller?.addMediaItem(resolved.toMediaItem())
            scheduleSessionSave()
        }
    }

    fun playNextInQueue(track: Track) {
        scope.launch {
            val currentQueue = _state.value.queue
            if (currentQueue.isEmpty()) {
                playTrack(track, listOf(track))
                return@launch
            }
            val currentIdx = _state.value.currentIndex.coerceAtLeast(0)
            val trackKey = normalizeTrackKey(track).ifBlank { normalizeSongKey(track.title) }
            if (currentQueue.getOrNull(currentIdx)?.let {
                    it.id == track.id ||
                        (trackKey.isNotEmpty() && normalizeTrackKey(it) == trackKey) ||
                        titlesLooselyMatch(it.title, track.title)
                } == true
            ) {
                return@launch
            }
            // Remove any upcoming duplicate before inserting at next slot
            val duplicateUpcomingIdx = currentQueue.withIndex().indexOfFirst { (idx, item) ->
                idx > currentIdx && (
                    item.id == track.id ||
                        (trackKey.isNotEmpty() && normalizeTrackKey(item) == trackKey) ||
                        titlesLooselyMatch(item.title, track.title)
                    )
            }
            if (duplicateUpcomingIdx > currentIdx) {
                removeFromQueue(duplicateUpcomingIdx)
            }

            val controller = ensureController()
            val offlinePath = repository.resolveOfflinePath(track.id)
            val resolved = if (offlinePath != null) track.copy(localPath = offlinePath) else track
            val latestQueue = _state.value.queue
            val insertIndex = (_state.value.currentIndex + 1).coerceIn(0, latestQueue.size)
            val updated = latestQueue.toMutableList().apply { add(insertIndex, resolved) }
            _state.update { it.copy(queue = updated) }
            controller?.addMediaItem(insertIndex, resolved.toMediaItem())
            scheduleSessionSave()
        }
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        val currentQueue = _state.value.queue
        val currentIdx = _state.value.currentIndex
        if (fromIndex !in currentQueue.indices || toIndex !in currentQueue.indices || fromIndex == toIndex) return

        val updated = currentQueue.toMutableList()
        val moved = updated.removeAt(fromIndex)
        updated.add(toIndex, moved)

        val newCurrentIdx = when (currentIdx) {
            fromIndex -> toIndex
            in (fromIndex + 1)..toIndex -> currentIdx - 1
            in toIndex until fromIndex -> currentIdx + 1
            else -> currentIdx
        }
        _state.update { it.copy(queue = updated, currentIndex = newCurrentIdx) }
        mediaController?.moveMediaItem(fromIndex, toIndex)
        scheduleSessionSave()
    }

    fun clearUpcomingQueue() {
        val currentIdx = _state.value.currentIndex
        val currentQueue = _state.value.queue
        if (currentIdx < 0 || currentIdx >= currentQueue.lastIndex) return
        val kept = currentQueue.take(currentIdx + 1)
        _state.update { it.copy(queue = kept) }
        mediaController?.let { controller ->
            val count = controller.mediaItemCount
            if (currentIdx + 1 < count) {
                controller.removeMediaItems(currentIdx + 1, count)
            }
        }
        scheduleSessionSave()
    }

    fun shuffleUpcomingQueue() {
        val currentIdx = _state.value.currentIndex
        val currentQueue = _state.value.queue
        if (currentIdx < 0 || currentQueue.size - currentIdx <= 2) return
        val prefix = currentQueue.take(currentIdx + 1)
        val shuffledUpcoming = currentQueue.drop(currentIdx + 1).shuffled()
        _state.update { it.copy(queue = prefix + shuffledUpcoming) }
        mediaController?.let { controller ->
            val count = controller.mediaItemCount
            if (currentIdx + 1 < count) {
                controller.removeMediaItems(currentIdx + 1, count)
            }
            controller.addMediaItems(shuffledUpcoming.map { it.toMediaItem() })
        }
        scheduleSessionSave()
    }

    fun jumpToQueueIndex(index: Int) {
        scope.launch {
            val controller = ensureController() ?: return@launch
            if (index in _state.value.queue.indices) {
                consecutiveErrorCount = 0
                controller.seekToDefaultPosition(index)
                controller.prepare()
                controller.play()
                scheduleSessionSave()
            }
        }
    }

    fun removeFromQueue(index: Int) {
        val currentQueue = _state.value.queue
        if (index !in currentQueue.indices || index == _state.value.currentIndex) return
        val updated = currentQueue.toMutableList().apply { removeAt(index) }
        val adjustedCurrent = if (index < _state.value.currentIndex) {
            _state.value.currentIndex - 1
        } else {
            _state.value.currentIndex
        }
        _state.update { it.copy(queue = updated, currentIndex = adjustedCurrent) }
        mediaController?.removeMediaItem(index)
        scheduleSessionSave()
    }

    fun togglePlayPause() {
        scope.launch {
            val controller = ensureController() ?: return@launch
            if (controller.isPlaying) {
                controller.pause()
            } else {
                consecutiveErrorCount = 0
                controller.volume = 1.0f
                if (controller.playbackState == Player.STATE_IDLE && _state.value.currentTrack != null) {
                    controller.prepare()
                } else if (controller.playbackState == Player.STATE_ENDED) {
                    controller.seekToDefaultPosition(0)
                }
                controller.play()
            }
        }
    }

    fun seekTo(positionMs: Long) {
        val clamped = positionMs.coerceAtLeast(0L)
        _positionMs.value = clamped
        mediaController?.seekTo(clamped)
        scheduleSessionSave()
    }

    fun skipNext() {
        scope.launch {
            val controller = ensureController() ?: return@launch
            consecutiveErrorCount = 0
            if (controller.hasNextMediaItem()) {
                controller.seekToNextMediaItem()
                controller.prepare()
                controller.play()
            } else if (_state.value.queue.isNotEmpty()) {
                val current = _state.value.currentTrack
                if (autoCreateQueue && current != null && _state.value.repeatMode == RepeatModeOption.OFF) {
                    autoExtendAndAdvanceIfEnded(current)
                } else {
                    controller.seekToDefaultPosition(0)
                    controller.prepare()
                    controller.play()
                }
            }
        }
    }

    fun skipPrevious() {
        scope.launch {
            val controller = ensureController() ?: return@launch
            consecutiveErrorCount = 0
            if (controller.currentPosition > 3500L) {
                controller.seekTo(0L)
            } else if (controller.hasPreviousMediaItem()) {
                controller.seekToPreviousMediaItem()
                controller.prepare()
                controller.play()
            } else {
                controller.seekTo(0L)
            }
        }
    }

    fun toggleShuffle() {
        scope.launch {
            val controller = ensureController() ?: return@launch
            controller.shuffleModeEnabled = !controller.shuffleModeEnabled
        }
    }

    fun cycleRepeatMode() {
        val next = when (_state.value.repeatMode) {
            RepeatModeOption.OFF -> RepeatModeOption.ALL
            RepeatModeOption.ALL -> RepeatModeOption.ONE
            RepeatModeOption.ONE -> RepeatModeOption.OFF
        }
        setRepeatMode(next)
        onRepeatModePersisted?.invoke(next)
    }

    fun setPlaybackParameters(speed: Float, pitch: Float = _state.value.playbackPitch) {
        _state.update { it.copy(playbackSpeed = speed, playbackPitch = pitch) }
        mediaController?.playbackParameters = PlaybackParameters(speed, pitch)
    }

    fun setEqualizerPreset(preset: EqualizerPreset) {
        PlaybackService.applyEqualizerPreset(preset)
    }

    fun setSleepTimer(option: SleepTimerOption) {
        sleepTimerJob?.cancel()
        mediaController?.volume = 1.0f
        if (option == SleepTimerOption.OFF) {
            _state.update { it.copy(activeSleepTimer = SleepTimerOption.OFF, sleepTimerRemainingSec = 0) }
            return
        }
        val totalSeconds = option.minutes * 60
        _state.update { it.copy(activeSleepTimer = option, sleepTimerRemainingSec = totalSeconds) }
        sleepTimerJob = scope.launch {
            var remaining = totalSeconds
            while (remaining > 0 && isActive) {
                delay(1_000L)
                remaining--
                if (sleepFadeOutEnabled && remaining in 1..10) {
                    mediaController?.volume = (remaining / 10f).coerceIn(0.05f, 1.0f)
                }
                _state.update { it.copy(sleepTimerRemainingSec = remaining) }
            }
            if (remaining <= 0) {
                mediaController?.pause()
                mediaController?.volume = 1.0f
                _state.update { it.copy(activeSleepTimer = SleepTimerOption.OFF, sleepTimerRemainingSec = 0) }
                scheduleSessionSave()
            }
        }
    }

    fun updateCurrentTrackMetadata(updated: Track) {
        _state.update { state ->
            val updatedQueue = state.queue.map { if (it.id == updated.id) updated else it }
            val updatedCurrent = if (state.currentTrack?.id == updated.id) updated else state.currentTrack
            state.copy(currentTrack = updatedCurrent, queue = updatedQueue)
        }
        scheduleSessionSave()
    }

    fun refreshTracksMetadata(updatedTracks: List<Track>) {
        if (updatedTracks.isEmpty()) return
        val byId = updatedTracks.associateBy { it.id }
        var changed = false
        _state.update { state ->
            val updatedQueue = state.queue.map { item ->
                val fresh = byId[item.id]
                if (fresh != null && (fresh.artworkUrl != item.artworkUrl || fresh.album != item.album || fresh.youtubeVideoId != item.youtubeVideoId)) {
                    changed = true
                    item.copy(
                        artworkUrl = fresh.artworkUrl ?: item.artworkUrl,
                        album = fresh.album.ifBlank { item.album },
                        youtubeVideoId = item.youtubeVideoId ?: fresh.youtubeVideoId
                    )
                } else {
                    item
                }
            }
            val current = state.currentTrack
            val freshCurrent = current?.let { byId[it.id] }
            val updatedCurrent = if (current != null && freshCurrent != null &&
                (freshCurrent.artworkUrl != current.artworkUrl || freshCurrent.album != current.album || freshCurrent.youtubeVideoId != current.youtubeVideoId)
            ) {
                changed = true
                current.copy(
                    artworkUrl = freshCurrent.artworkUrl ?: current.artworkUrl,
                    album = freshCurrent.album.ifBlank { current.album },
                    youtubeVideoId = current.youtubeVideoId ?: freshCurrent.youtubeVideoId
                )
            } else {
                current
            }
            if (!changed) state else state.copy(currentTrack = updatedCurrent, queue = updatedQueue)
        }
        if (changed) {
            scheduleSessionSave()
        }
    }

    fun clearError() {
        _state.update { it.copy(errorMessage = null) }
    }

    fun updateNavigationState(
        wasPlayerExpanded: Boolean,
        lastRouteKey: String,
        lastPlaylistId: Long? = null,
        lastPlaylistName: String? = null,
        lastCuratedId: String? = null
    ) {
        navSnapshot = navSnapshot.copy(
            wasPlayerExpanded = wasPlayerExpanded,
            lastRouteKey = lastRouteKey,
            lastPlaylistId = lastPlaylistId,
            lastPlaylistName = lastPlaylistName,
            lastCuratedId = lastCuratedId
        )
        scheduleSessionSave()
    }

    fun persistSessionImmediately() {
        val current = _state.value
        val livePos = mediaController?.currentPosition?.coerceAtLeast(0L) ?: _positionMs.value
        lastSavedPositionMs = livePos
        val session = navSnapshot.copy(
            queue = current.queue,
            currentIndex = current.currentIndex,
            positionMs = livePos,
            shuffleEnabled = current.shuffleEnabled,
            contentModeName = current.contentMode.name
        )
        scope.launch(Dispatchers.IO) {
            preferences.savePlaybackSession(session)
        }
    }

    private fun scheduleSessionSave() {
        saveSessionJob?.cancel()
        saveSessionJob = scope.launch {
            delay(400L)
            val current = _state.value
            val livePos = mediaController?.currentPosition?.coerceAtLeast(0L) ?: _positionMs.value
            lastSavedPositionMs = livePos
            val session = navSnapshot.copy(
                queue = current.queue,
                currentIndex = current.currentIndex,
                positionMs = livePos,
                shuffleEnabled = current.shuffleEnabled,
                contentModeName = current.contentMode.name
            )
            withContext(Dispatchers.IO) {
                preferences.savePlaybackSession(session)
            }
        }
    }

    private fun startPositionTicker() {
        positionTickerJob?.cancel()
        positionTickerJob = scope.launch {
            var tickCount = 0
            while (isActive) {
                syncProgressFromPlayer()
                tickCount++
                // Periodic checkpoint every ~15s only when position meaningfully advanced
                if (tickCount % 38 == 0) {
                    val livePos = _positionMs.value
                    if (kotlin.math.abs(livePos - lastSavedPositionMs) >= 5_000L) {
                        lastSavedPositionMs = livePos
                        val current = _state.value
                        val session = navSnapshot.copy(
                            queue = current.queue,
                            currentIndex = current.currentIndex,
                            positionMs = livePos,
                            shuffleEnabled = current.shuffleEnabled,
                            contentModeName = current.contentMode.name
                        )
                        launch(Dispatchers.IO) { preferences.savePlaybackSession(session) }
                    }
                }
                delay(400L)
            }
        }
    }

    private fun syncProgressFromPlayer() {
        val controller = mediaController ?: return
        val reportedDuration = controller.duration.takeIf { it > 0L }
        val duration = (reportedDuration ?: ((_state.value.currentTrack?.durationSec ?: 0L) * 1000L))
            .coerceAtLeast(0L)
        _positionMs.value = controller.currentPosition.coerceAtLeast(0L)
        val playing = controller.isPlaying
        if (_state.value.durationMs != duration || _state.value.isPlaying != playing) {
            _state.update {
                it.copy(
                    durationMs = duration,
                    isPlaying = playing
                )
            }
        }
    }

    private fun recordCurrentTrackIfNeeded() {
        val track = _state.value.currentTrack ?: return
        if (track.id == lastRecordedTrackId) return
        lastRecordedTrackId = track.id
        scope.launch(Dispatchers.IO) {
            repository.recordPlay(track)
        }
    }

    private fun RepeatModeOption.toPlayerRepeatMode(): Int = when (this) {
        RepeatModeOption.OFF -> Player.REPEAT_MODE_OFF
        RepeatModeOption.ALL -> Player.REPEAT_MODE_ALL
        RepeatModeOption.ONE -> Player.REPEAT_MODE_ONE
    }

    private fun Int.toRepeatOption(): RepeatModeOption = when (this) {
        Player.REPEAT_MODE_ALL -> RepeatModeOption.ALL
        Player.REPEAT_MODE_ONE -> RepeatModeOption.ONE
        else -> RepeatModeOption.OFF
    }

    private fun Track.hasPlayableUri(): Boolean {
        if (!localPath.isNullOrBlank()) {
            if (localPath.startsWith("content://") || File(localPath).exists()) return true
        }
        return streamUrl.isNotBlank()
    }

    private fun Track.toMediaItem(): MediaItem {
        val uri: Uri = when {
            !localPath.isNullOrBlank() && localPath.startsWith("content://") -> localPath.toUri()
            !localPath.isNullOrBlank() && File(localPath).exists() -> Uri.fromFile(File(localPath))
            else -> runCatching { streamUrl.trim().toUri() }.getOrDefault(Uri.EMPTY)
        }
        val artworkUri = artworkUrl?.takeIf { it.isNotBlank() }?.let { url ->
            runCatching {
                if (url.startsWith("/")) Uri.fromFile(File(url)) else url.toUri()
            }.getOrNull()
        }
        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(album)
            .setArtworkUri(artworkUri)
            .build()

        return MediaItem.Builder()
            .setMediaId(id)
            .setUri(uri)
            .setMediaMetadata(metadata)
            .build()
    }
}
