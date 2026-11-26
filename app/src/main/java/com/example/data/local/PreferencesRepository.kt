package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AccentPalette
import com.example.model.AppThemeMode
import com.example.model.AudioQualityTier
import com.example.model.CatalogProvider
import com.example.model.EqualizerPreset
import com.example.model.HdAudioConfig
import com.example.model.PlayerStyle
import com.example.model.RepeatModeOption
import com.example.model.SavedPlaybackSession
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "amusic_prefs")

data class AmusicSettings(
    val themeMode: AppThemeMode = AppThemeMode.DARK,
    val dynamicColor: Boolean = false,
    val accentPalette: AccentPalette = AccentPalette.ELECTRIC_ROSE,
    val playerStyle: PlayerStyle = PlayerStyle.MATERIAL_YOU,
    val catalogProvider: CatalogProvider = CatalogProvider.ITUNES,
    val playbackSpeed: Float = 1.0f,
    val autoSkipOnError: Boolean = true,
    val showAudioQualityBadge: Boolean = true,
    val repeatMode: RepeatModeOption = RepeatModeOption.OFF,
    val autoCreateQueue: Boolean = true,
    val audioQuality: AudioQualityTier = AudioQualityTier.HD_STUDIO,
    val hdAudioConfig: HdAudioConfig = HdAudioConfig(),
    val resumeLastSession: Boolean = true,
    val sleepTimerFadeOut: Boolean = true
)

class PreferencesRepository(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val ACCENT_PALETTE = stringPreferencesKey("accent_palette")
        val PLAYER_STYLE = stringPreferencesKey("player_style")
        val CATALOG_PROVIDER = stringPreferencesKey("catalog_provider")
        val PLAYBACK_SPEED = floatPreferencesKey("playback_speed")
        val AUTO_SKIP_ERROR = booleanPreferencesKey("auto_skip_error")
        val SHOW_QUALITY_BADGE = booleanPreferencesKey("show_quality_badge")
        val REPEAT_MODE = stringPreferencesKey("repeat_mode")
        val AUTO_CREATE_QUEUE = booleanPreferencesKey("auto_create_queue")
        val RECENT_SEARCHES = stringPreferencesKey("recent_searches")

        // HD Audio Engine & Quality
        val AUDIO_QUALITY = stringPreferencesKey("audio_quality")
        val HD_AUDIO_ENABLED = booleanPreferencesKey("hd_audio_enabled")
        val EQ_PRESET = stringPreferencesKey("eq_preset")
        val CUSTOM_EQ_BANDS = stringPreferencesKey("custom_eq_bands")
        val USE_CUSTOM_EQ = booleanPreferencesKey("use_custom_eq")
        val BASS_BOOST = intPreferencesKey("bass_boost_strength")
        val VIRTUALIZER = intPreferencesKey("virtualizer_strength")
        val LOUDNESS_GAIN = intPreferencesKey("loudness_gain_mb")
        val SKIP_SILENCE = booleanPreferencesKey("skip_silence")

        // App State & Playback Restoration
        val RESUME_LAST_SESSION = booleanPreferencesKey("resume_last_session")
        val SLEEP_FADE_OUT = booleanPreferencesKey("sleep_fade_out")
        val SAVED_SESSION_JSON = stringPreferencesKey("saved_playback_session_json")
    }

    val settingsFlow: Flow<AmusicSettings> = context.dataStore.data.map { prefs ->
        val customBands = prefs[Keys.CUSTOM_EQ_BANDS]
            ?.split(",")
            ?.mapNotNull { it.trim().toIntOrNull() }
            .orEmpty()
        val hdConfig = HdAudioConfig(
            hdAudioEnabled = prefs[Keys.HD_AUDIO_ENABLED] ?: true,
            preset = prefs[Keys.EQ_PRESET]?.let {
                runCatching { EqualizerPreset.valueOf(it) }.getOrNull()
            } ?: EqualizerPreset.HD_STUDIO,
            customBandsMb = customBands,
            useCustomBands = prefs[Keys.USE_CUSTOM_EQ] ?: false,
            bassBoostStrength = prefs[Keys.BASS_BOOST] ?: 350,
            virtualizerStrength = prefs[Keys.VIRTUALIZER] ?: 300,
            loudnessGainMb = prefs[Keys.LOUDNESS_GAIN] ?: 350,
            skipSilence = prefs[Keys.SKIP_SILENCE] ?: false
        )
        AmusicSettings(
            themeMode = prefs[Keys.THEME_MODE]?.let {
                runCatching { AppThemeMode.valueOf(it) }.getOrNull()
            } ?: AppThemeMode.DARK,
            dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: false,
            accentPalette = prefs[Keys.ACCENT_PALETTE]?.let {
                runCatching { AccentPalette.valueOf(it) }.getOrNull()
            } ?: AccentPalette.ELECTRIC_ROSE,
            playerStyle = prefs[Keys.PLAYER_STYLE]?.let {
                runCatching { PlayerStyle.valueOf(it) }.getOrNull()
            } ?: PlayerStyle.MATERIAL_YOU,
            catalogProvider = prefs[Keys.CATALOG_PROVIDER]?.let {
                runCatching { CatalogProvider.valueOf(it) }.getOrNull()
            } ?: CatalogProvider.ITUNES,
            playbackSpeed = prefs[Keys.PLAYBACK_SPEED] ?: 1.0f,
            autoSkipOnError = prefs[Keys.AUTO_SKIP_ERROR] ?: true,
            showAudioQualityBadge = prefs[Keys.SHOW_QUALITY_BADGE] ?: true,
            repeatMode = prefs[Keys.REPEAT_MODE]?.let {
                runCatching { RepeatModeOption.valueOf(it) }.getOrNull()
            } ?: RepeatModeOption.OFF,
            autoCreateQueue = prefs[Keys.AUTO_CREATE_QUEUE] ?: true,
            audioQuality = prefs[Keys.AUDIO_QUALITY]?.let {
                runCatching { AudioQualityTier.valueOf(it) }.getOrNull()
            } ?: AudioQualityTier.HD_STUDIO,
            hdAudioConfig = hdConfig,
            resumeLastSession = prefs[Keys.RESUME_LAST_SESSION] ?: true,
            sleepTimerFadeOut = prefs[Keys.SLEEP_FADE_OUT] ?: true
        )
    }

    val recentSearchesFlow: Flow<List<String>> = context.dataStore.data.map { prefs ->
        prefs[Keys.RECENT_SEARCHES]
            ?.split("|")
            ?.filter { it.isNotBlank() }
            ?: emptyList()
    }

    val savedSessionFlow: Flow<SavedPlaybackSession> = context.dataStore.data.map { prefs ->
        decodeSession(prefs[Keys.SAVED_SESSION_JSON])
    }

    suspend fun getSavedSessionOnce(): SavedPlaybackSession {
        val raw = context.dataStore.data.first()[Keys.SAVED_SESSION_JSON]
        return decodeSession(raw)
    }

    suspend fun getSettingsOnce(): AmusicSettings = settingsFlow.first()

    suspend fun savePlaybackSession(session: SavedPlaybackSession) {
        val trimmedQueue = session.queue.take(60)
        val clampedIdx = if (trimmedQueue.isEmpty()) -1 else session.currentIndex.coerceIn(0, trimmedQueue.lastIndex)
        val normalized = session.copy(queue = trimmedQueue, currentIndex = clampedIdx)
        val encoded = json.encodeToString(normalized)
        context.dataStore.edit { it[Keys.SAVED_SESSION_JSON] = encoded }
    }

    suspend fun updateNavigationSnapshot(
        wasPlayerExpanded: Boolean,
        lastRouteKey: String,
        lastPlaylistId: Long? = null,
        lastPlaylistName: String? = null,
        lastCuratedId: String? = null
    ) {
        context.dataStore.edit { prefs ->
            val current = decodeSession(prefs[Keys.SAVED_SESSION_JSON])
            val updated = current.copy(
                wasPlayerExpanded = wasPlayerExpanded,
                lastRouteKey = lastRouteKey,
                lastPlaylistId = lastPlaylistId,
                lastPlaylistName = lastPlaylistName,
                lastCuratedId = lastCuratedId
            )
            prefs[Keys.SAVED_SESSION_JSON] = json.encodeToString(updated)
        }
    }

    private fun decodeSession(raw: String?): SavedPlaybackSession {
        if (raw.isNullOrBlank()) return SavedPlaybackSession()
        return runCatching { json.decodeFromString<SavedPlaybackSession>(raw) }
            .getOrDefault(SavedPlaybackSession())
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    }

    suspend fun setAccentPalette(palette: AccentPalette) {
        context.dataStore.edit { it[Keys.ACCENT_PALETTE] = palette.name }
    }

    suspend fun setPlayerStyle(style: PlayerStyle) {
        context.dataStore.edit { it[Keys.PLAYER_STYLE] = style.name }
    }

    suspend fun setCatalogProvider(provider: CatalogProvider) {
        context.dataStore.edit { it[Keys.CATALOG_PROVIDER] = provider.name }
    }

    suspend fun setPlaybackSpeed(speed: Float) {
        context.dataStore.edit { it[Keys.PLAYBACK_SPEED] = speed }
    }

    suspend fun setAutoSkipOnError(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_SKIP_ERROR] = enabled }
    }

    suspend fun setShowQualityBadge(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SHOW_QUALITY_BADGE] = enabled }
    }

    suspend fun setRepeatMode(mode: RepeatModeOption) {
        context.dataStore.edit { it[Keys.REPEAT_MODE] = mode.name }
    }

    suspend fun setAutoCreateQueue(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_CREATE_QUEUE] = enabled }
    }

    suspend fun setAudioQuality(tier: AudioQualityTier) {
        context.dataStore.edit {
            it[Keys.AUDIO_QUALITY] = tier.name
            if (tier == AudioQualityTier.HD_STUDIO) {
                it[Keys.HD_AUDIO_ENABLED] = true
            }
        }
    }

    suspend fun saveHdAudioConfig(config: HdAudioConfig) {
        context.dataStore.edit {
            it[Keys.HD_AUDIO_ENABLED] = config.hdAudioEnabled
            it[Keys.EQ_PRESET] = config.preset.name
            it[Keys.USE_CUSTOM_EQ] = config.useCustomBands
            it[Keys.CUSTOM_EQ_BANDS] = config.customBandsMb.joinToString(",")
            it[Keys.BASS_BOOST] = config.bassBoostStrength.coerceIn(0, 1000)
            it[Keys.VIRTUALIZER] = config.virtualizerStrength.coerceIn(0, 1000)
            it[Keys.LOUDNESS_GAIN] = config.loudnessGainMb.coerceIn(0, 1000)
            it[Keys.SKIP_SILENCE] = config.skipSilence
        }
    }

    suspend fun setResumeLastSession(enabled: Boolean) {
        context.dataStore.edit { it[Keys.RESUME_LAST_SESSION] = enabled }
    }

    suspend fun setSleepTimerFadeOut(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SLEEP_FADE_OUT] = enabled }
    }

    suspend fun addRecentSearch(query: String) {
        val clean = query.trim().replace("|", "")
        if (clean.isBlank()) return
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.RECENT_SEARCHES]
                ?.split("|")
                ?.filter { it.isNotBlank() && !it.equals(clean, ignoreCase = true) }
                ?: emptyList()
            val updated = (listOf(clean) + current).take(8)
            prefs[Keys.RECENT_SEARCHES] = updated.joinToString("|")
        }
    }

    suspend fun clearRecentSearches() {
        context.dataStore.edit { it.remove(Keys.RECENT_SEARCHES) }
    }
}
