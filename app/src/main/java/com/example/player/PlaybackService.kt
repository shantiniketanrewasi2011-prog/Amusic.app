package com.example.player

import android.app.PendingIntent
import android.content.Intent
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.example.MainActivity
import com.example.model.AudioFormatDiagnostics
import com.example.model.EqualizerPreset
import com.example.model.HdAudioConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        setMediaNotificationProvider(DefaultMediaNotificationProvider.Builder(this).build())

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent("Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Arythm/1.0")
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(30_000)
            .setAllowCrossProtocolRedirects(true)

        val dataSourceFactory = DefaultDataSource.Factory(this, httpFactory)

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                15_000, // minBufferMs
                50_000, // maxBufferMs
                1_500,  // bufferForPlaybackMs
                3_000   // bufferForPlaybackAfterRebufferMs
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        // Use standard hardware PCM output so Android Equalizer/BassBoost/Virtualizer DSP works glitch-free
        val renderersFactory = DefaultRenderersFactory(this)
            .setEnableAudioFloatOutput(false)
            .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF)

        // Always prefer highest available audio bitrate and channel count
        val trackSelector = DefaultTrackSelector(this).apply {
            parameters = buildUponParameters()
                .setMaxAudioBitrate(Int.MAX_VALUE)
                .setMaxAudioChannelCount(Int.MAX_VALUE)
                .build()
        }

        val player = ExoPlayer.Builder(this, renderersFactory)
            .setTrackSelector(trackSelector)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .setLoadControl(loadControl)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setPauseAtEndOfMediaItems(false)
            .build()

        runCatching { player.skipSilenceEnabled = _hdConfig.value.skipSilence }
        activePlayer = player

        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                currentAudioSessionId = audioSessionId
                attachOrRefreshEffects(audioSessionId)
            }

            override fun onTracksChanged(tracks: Tracks) {
                runCatching { updateAudioDiagnostics(player.audioFormat, tracks) }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    runCatching { updateAudioDiagnostics(player.audioFormat, player.currentTracks) }
                }
            }
        })
        currentAudioSessionId = player.audioSessionId
        attachOrRefreshEffects(currentAudioSessionId)

        val sessionActivityIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        mediaSession = runCatching {
            MediaSession.Builder(this, player)
                .setSessionActivity(sessionActivityIntent)
                .build()
        }.getOrNull()
        isSessionActive = mediaSession != null
    }

    private fun updateAudioDiagnostics(audioFormat: Format?, tracks: Tracks) {
        val trackFormat = audioFormat ?: tracks.groups
            .asSequence()
            .filter { it.type == C.TRACK_TYPE_AUDIO && it.isSelected }
            .flatMap { group ->
                (0 until group.length).asSequence().map { idx -> group.getTrackFormat(idx) }
            }
            .firstOrNull()

        val sampleRate = trackFormat?.sampleRate?.takeIf { it > 0 } ?: 48_000
        val channels = trackFormat?.channelCount?.takeIf { it > 0 } ?: 2
        val bitrate = trackFormat?.bitrate?.takeIf { it > 0 }?.div(1000) ?: 320
        val mime = trackFormat?.sampleMimeType ?: trackFormat?.codecs
        val codecLabel = when {
            mime == null -> "AAC-LC · 320K HD PCM"
            mime.contains("flac", ignoreCase = true) -> "FLAC Lossless"
            mime.contains("wav", ignoreCase = true) || mime.contains("raw", ignoreCase = true) -> "PCM Lossless"
            mime.contains("mp4a", ignoreCase = true) || mime.contains("aac", ignoreCase = true) -> "AAC-LC HD"
            mime.contains("opus", ignoreCase = true) -> "Opus HD"
            mime.contains("mpeg", ignoreCase = true) -> "MP3 320K"
            else -> mime.substringAfter('/').uppercase()
        }

        _audioDiagnostics.update {
            it.copy(
                codec = codecLabel,
                sampleRateHz = sampleRate,
                channelCount = channels,
                bitrateKbps = bitrate,
                floatOutputActive = false,
                dspActive = _hdConfig.value.hdAudioEnabled
            )
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return super.onStartCommand(intent, flags, startId)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null ||
            (!player.playWhenReady && !player.isPlaying) ||
            player.mediaItemCount == 0 ||
            player.playbackState == Player.STATE_ENDED
        ) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        isSessionActive = false
        releaseAllEffects()
        activePlayer = null
        currentAudioSessionId = C.AUDIO_SESSION_ID_UNSET
        mediaSession?.run {
            player.release()
            release()
            mediaSession = null
        }
        super.onDestroy()
    }

    companion object {
        @Volatile
        var isSessionActive: Boolean = false
            private set

        private val dspExecutor = java.util.concurrent.Executors.newSingleThreadExecutor()
        private var activePlayer: ExoPlayer? = null
        private var equalizer: Equalizer? = null
        private var bassBoost: BassBoost? = null
        private var virtualizer: Virtualizer? = null
        private var loudnessEnhancer: LoudnessEnhancer? = null
        private var currentAudioSessionId: Int = C.AUDIO_SESSION_ID_UNSET
        private var effectsSessionId: Int = C.AUDIO_SESSION_ID_UNSET
        private var appliedConfigForSession: HdAudioConfig? = null

        private val _hdConfig = MutableStateFlow(HdAudioConfig())
        val hdConfig: StateFlow<HdAudioConfig> = _hdConfig.asStateFlow()

        private val _activePreset = MutableStateFlow(EqualizerPreset.HD_STUDIO)
        val activePreset: StateFlow<EqualizerPreset> = _activePreset.asStateFlow()

        private val _audioDiagnostics = MutableStateFlow(AudioFormatDiagnostics())
        val audioDiagnostics: StateFlow<AudioFormatDiagnostics> = _audioDiagnostics.asStateFlow()

        fun applyEqualizerPreset(preset: EqualizerPreset) {
            val updated = _hdConfig.value.copy(
                hdAudioEnabled = true,
                preset = preset,
                useCustomBands = false
            )
            applyHdAudioConfig(updated)
        }

        fun applyHdAudioConfig(config: HdAudioConfig) {
            val skipChanged = _hdConfig.value.skipSilence != config.skipSilence
            val configChanged = _hdConfig.value != config
            _hdConfig.value = config
            _activePreset.value = config.preset
            if (skipChanged) {
                runCatching { activePlayer?.skipSilenceEnabled = config.skipSilence }
            }
            if (configChanged) {
                _audioDiagnostics.update { it.copy(dspActive = config.hdAudioEnabled) }
            }

            val sessionId = currentAudioSessionId
            dspExecutor.execute {
                if (!config.hdAudioEnabled) {
                    if (appliedConfigForSession != config || effectsSessionId != C.AUDIO_SESSION_ID_UNSET) {
                        disableAllEffects()
                        appliedConfigForSession = config
                    }
                    return@execute
                }
                if (sessionId != C.AUDIO_SESSION_ID_UNSET && sessionId > 0) {
                    if (appliedConfigForSession == config && effectsSessionId == sessionId) {
                        return@execute
                    }
                    attachOrRefreshEffectsInternal(sessionId)
                }
            }
        }

        private fun attachOrRefreshEffects(audioSessionId: Int) {
            dspExecutor.execute {
                attachOrRefreshEffectsInternal(audioSessionId)
            }
        }

        private fun attachOrRefreshEffectsInternal(audioSessionId: Int) {
            if (audioSessionId == C.AUDIO_SESSION_ID_UNSET || audioSessionId <= 0) return
            val config = _hdConfig.value
            if (!config.hdAudioEnabled) {
                disableAllEffects()
                appliedConfigForSession = config
                return
            }

            if (effectsSessionId != C.AUDIO_SESSION_ID_UNSET && effectsSessionId != audioSessionId) {
                releaseAllEffectsInternal()
            }
            effectsSessionId = audioSessionId
            appliedConfigForSession = config

            // 1. 5-Band Graphic Equalizer
            runCatching {
                if (equalizer == null) {
                    equalizer = Equalizer(0, audioSessionId)
                }
                val eq = equalizer ?: return@runCatching
                if (!eq.hasControl()) return@runCatching
                eq.enabled = true
                val bands = eq.numberOfBands.toInt()
                val range = eq.bandLevelRange
                val minLevel = range[0]
                val maxLevel = range[1]
                val centerFreqs = (0 until bands).map { idx -> eq.getCenterFreq(idx.toShort()) / 1000 }
                _audioDiagnostics.update {
                    it.copy(
                        bandCenterFreqHz = centerFreqs,
                        bandMinMb = minLevel.toInt(),
                        bandMaxMb = maxLevel.toInt(),
                        dspActive = true
                    )
                }

                for (i in 0 until bands) {
                    val target = if (config.useCustomBands && i < config.customBandsMb.size) {
                        config.customBandsMb[i]
                    } else {
                        config.preset.bandLevelsMb.getOrElse(i) { 0 }.toInt()
                    }
                    val clamped = target.coerceIn(minLevel.toInt(), maxLevel.toInt()).toShort()
                    eq.setBandLevel(i.toShort(), clamped)
                }
            }

            // 2. Deep Bass Boost
            runCatching {
                if (bassBoost == null) {
                    bassBoost = BassBoost(0, audioSessionId)
                }
                bassBoost?.let { bb ->
                    if (!bb.hasControl()) return@let
                    val strength = config.bassBoostStrength.coerceIn(0, 1000).toShort()
                    bb.enabled = strength > 0
                    if (bb.strengthSupported && strength > 0) {
                        bb.setStrength(strength)
                    }
                }
            }

            // 3. 3D Surround / Spatial Virtualizer
            runCatching {
                if (virtualizer == null) {
                    virtualizer = Virtualizer(0, audioSessionId)
                }
                virtualizer?.let { v ->
                    if (!v.hasControl()) return@let
                    val strength = config.virtualizerStrength.coerceIn(0, 1000).toShort()
                    v.enabled = strength > 0
                    if (v.strengthSupported && strength > 0) {
                        v.setStrength(strength)
                    }
                }
            }

            // 4. HD Loudness & Clarity Gain
            runCatching {
                if (loudnessEnhancer == null) {
                    loudnessEnhancer = LoudnessEnhancer(audioSessionId)
                }
                loudnessEnhancer?.let { le ->
                    if (!le.hasControl()) return@let
                    val gain = config.loudnessGainMb.coerceIn(0, 1000)
                    le.enabled = gain > 0
                    if (gain > 0) {
                        le.setTargetGain(gain)
                    }
                }
            }
        }

        private fun disableAllEffects() {
            runCatching { equalizer?.enabled = false }
            runCatching { bassBoost?.enabled = false }
            runCatching { virtualizer?.enabled = false }
            runCatching { loudnessEnhancer?.enabled = false }
        }

        private fun releaseAllEffects() {
            dspExecutor.execute {
                releaseAllEffectsInternal()
            }
        }

        private fun releaseAllEffectsInternal() {
            runCatching { equalizer?.release() }
            runCatching { bassBoost?.release() }
            runCatching { virtualizer?.release() }
            runCatching { loudnessEnhancer?.release() }
            equalizer = null
            bassBoost = null
            virtualizer = null
            loudnessEnhancer = null
            effectsSessionId = C.AUDIO_SESSION_ID_UNSET
            appliedConfigForSession = null
        }
    }
}
