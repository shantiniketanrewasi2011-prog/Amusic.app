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
import com.example.model.AlbumCollection
import com.example.model.AppThemeMode
import com.example.model.AppUpdateConfig
import com.example.model.AudioQualityTier
import com.example.model.CatalogProvider
import com.example.model.EqualizerPreset
import com.example.model.HdAudioConfig
import com.example.model.PlayerStyle
import com.example.model.RepeatModeOption
import com.example.model.SavedPlaybackSession
import com.example.model.SpotifySyncProfile
import com.example.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import androidx.datastore.preferences.core.emptyPreferences
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.IOException

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "amusic_prefs")
private val Context.sessionDataStore: DataStore<Preferences> by preferencesDataStore(name = "arythm_session_prefs")

data class AmusicSettings(
    val themeMode: AppThemeMode = AppThemeMode.LIGHT,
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

        // Admin & Update Publisher Config
        val UPDATE_CONFIG_JSON = stringPreferencesKey("admin_update_config_json")

        // Custom User Home Flash Card Songs
        val CUSTOM_FLASH_CARD_TRACKS_JSON = stringPreferencesKey("custom_flash_card_tracks_json")

        // Selected Favorite Singers
        val SELECTED_SINGERS = stringPreferencesKey("selected_singers")

        // Library Saved Albums & Spotify Taste Sync
        val SAVED_ALBUMS_JSON = stringPreferencesKey("saved_albums_json")
        val SPOTIFY_PROFILE_JSON = stringPreferencesKey("spotify_profile_json")
    }

    private val safePrefsData: Flow<Preferences> = context.dataStore.data.catch { err ->
        if (err is IOException) emit(emptyPreferences()) else throw err
    }

    private val safeSessionPrefsData: Flow<Preferences> = context.sessionDataStore.data.catch { err ->
        if (err is IOException) emit(emptyPreferences()) else throw err
    }

    val settingsFlow: Flow<AmusicSettings> = safePrefsData.map { prefs ->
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
            } ?: AppThemeMode.LIGHT,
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
    }.flowOn(Dispatchers.Default).distinctUntilChanged()

    val recentSearchesFlow: Flow<List<String>> = safePrefsData.map { prefs ->
        prefs[Keys.RECENT_SEARCHES]
            ?.split("|")
            ?.filter { it.isNotBlank() }
            ?: emptyList()
    }.flowOn(Dispatchers.Default).distinctUntilChanged()

    val updateConfigFlow: Flow<AppUpdateConfig> = safePrefsData.map { prefs ->
        decodeUpdateConfig(prefs[Keys.UPDATE_CONFIG_JSON])
    }.flowOn(Dispatchers.Default).distinctUntilChanged()

    suspend fun getUpdateConfigOnce(): AppUpdateConfig = withContext(Dispatchers.IO) {
        val raw = runCatching { safePrefsData.first()[Keys.UPDATE_CONFIG_JSON] }.getOrNull()
        decodeUpdateConfig(raw)
    }

    suspend fun saveUpdateConfig(config: AppUpdateConfig) = withContext(Dispatchers.IO) {
        val encoded = json.encodeToString(config)
        context.dataStore.edit { it[Keys.UPDATE_CONFIG_JSON] = encoded }
    }

    val customFlashCardTracksFlow: Flow<List<Track>> = safePrefsData.map { prefs ->
        decodeTrackList(prefs[Keys.CUSTOM_FLASH_CARD_TRACKS_JSON])
    }.flowOn(Dispatchers.Default).distinctUntilChanged()

    suspend fun saveCustomFlashCardTracks(tracks: List<Track>) = withContext(Dispatchers.IO) {
        val trimmed = tracks.distinctBy { it.id }.take(15)
        val encoded = json.encodeToString(trimmed)
        context.dataStore.edit { it[Keys.CUSTOM_FLASH_CARD_TRACKS_JSON] = encoded }
    }

    val savedAlbumsFlow: Flow<List<AlbumCollection>> = safePrefsData.map { prefs ->
        decodeAlbumList(prefs[Keys.SAVED_ALBUMS_JSON])
    }.flowOn(Dispatchers.Default).distinctUntilChanged()

    suspend fun toggleSaveAlbum(album: AlbumCollection): Boolean = withContext(Dispatchers.IO) {
        var nowSaved = false
        context.dataStore.edit { prefs ->
            val current = decodeAlbumList(prefs[Keys.SAVED_ALBUMS_JSON])
            val exists = current.any {
                it.id == album.id || it.title.equals(album.title, ignoreCase = true)
            }
            val updated = if (exists) {
                nowSaved = false
                current.filterNot {
                    it.id == album.id || it.title.equals(album.title, ignoreCase = true)
                }
            } else {
                nowSaved = true
                (listOf(album) + current).distinctBy { it.title.lowercase() }.take(40)
            }
            prefs[Keys.SAVED_ALBUMS_JSON] = json.encodeToString(updated)
        }
        nowSaved
    }

    val selectedSingersFlow: Flow<List<String>> = safePrefsData.map { prefs ->
        val raw = prefs[Keys.SELECTED_SINGERS]
        if (raw.isNullOrBlank()) {
            listOf("Kaka", "Zain Zohaib", "Arijit Singh", "Karan Aujla", "Lakisha Rani")
        } else {
            raw.split("|").map { it.trim() }.filter { it.isNotBlank() }
        }
    }.flowOn(Dispatchers.Default).distinctUntilChanged()

    suspend fun saveSelectedSingers(singers: List<String>) = withContext(Dispatchers.IO) {
        val clean = singers.map { it.trim() }.filter { it.isNotBlank() }.distinct().take(10)
        context.dataStore.edit { it[Keys.SELECTED_SINGERS] = clean.joinToString("|") }
    }

    val spotifyProfileFlow: Flow<SpotifySyncProfile> = safePrefsData.map { prefs ->
        decodeSpotifyProfile(prefs[Keys.SPOTIFY_PROFILE_JSON])
    }.flowOn(Dispatchers.Default).distinctUntilChanged()

    suspend fun getSpotifyProfileOnce(): SpotifySyncProfile = withContext(Dispatchers.IO) {
        val raw = runCatching { safePrefsData.first()[Keys.SPOTIFY_PROFILE_JSON] }.getOrNull()
        decodeSpotifyProfile(raw)
    }

    suspend fun saveSpotifyProfile(profile: SpotifySyncProfile) = withContext(Dispatchers.IO) {
        val encoded = json.encodeToString(profile)
        context.dataStore.edit { it[Keys.SPOTIFY_PROFILE_JSON] = encoded }
    }

    suspend fun clearSpotifyProfile() = withContext(Dispatchers.IO) {
        context.dataStore.edit { it.remove(Keys.SPOTIFY_PROFILE_JSON) }
    }

    val savedSessionFlow: Flow<SavedPlaybackSession> = safeSessionPrefsData.map { prefs ->
        decodeSession(prefs[Keys.SAVED_SESSION_JSON])
    }.flowOn(Dispatchers.Default).distinctUntilChanged()

    suspend fun getSavedSessionOnce(): SavedPlaybackSession = withContext(Dispatchers.IO) {
        val fromSessionStore = runCatching { safeSessionPrefsData.first()[Keys.SAVED_SESSION_JSON] }.getOrNull()
        if (!fromSessionStore.isNullOrBlank()) {
            return@withContext decodeSession(fromSessionStore)
        }
        val legacyRaw = runCatching { safePrefsData.first()[Keys.SAVED_SESSION_JSON] }.getOrNull()
        decodeSession(legacyRaw)
    }

    suspend fun getSettingsOnce(): AmusicSettings = withContext(Dispatchers.IO) { settingsFlow.first() }

    suspend fun savePlaybackSession(session: SavedPlaybackSession) = withContext(Dispatchers.IO) {
        val trimmedQueue = session.queue.take(60)
        val clampedIdx = if (trimmedQueue.isEmpty()) -1 else session.currentIndex.coerceIn(0, trimmedQueue.lastIndex)
        val normalized = session.copy(queue = trimmedQueue, currentIndex = clampedIdx)
        val encoded = json.encodeToString(normalized)
        context.sessionDataStore.edit { it[Keys.SAVED_SESSION_JSON] = encoded }
    }

    suspend fun updateNavigationSnapshot(
        wasPlayerExpanded: Boolean,
        lastRouteKey: String,
        lastPlaylistId: Long? = null,
        lastPlaylistName: String? = null,
        lastCuratedId: String? = null
    ) = withContext(Dispatchers.IO) {
        context.sessionDataStore.edit { prefs ->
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

    private fun decodeUpdateConfig(raw: String?): AppUpdateConfig {
        if (raw.isNullOrBlank()) return AppUpdateConfig()
        return runCatching { json.decodeFromString<AppUpdateConfig>(raw) }
            .getOrDefault(AppUpdateConfig())
    }

    private fun decodeTrackList(raw: String?): List<Track> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<Track>>(raw) }
            .getOrDefault(emptyList())
    }

    private fun decodeAlbumList(raw: String?): List<AlbumCollection> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<AlbumCollection>>(raw) }
            .getOrDefault(emptyList())
    }

    private fun decodeSpotifyProfile(raw: String?): SpotifySyncProfile {
        if (raw.isNullOrBlank()) return SpotifySyncProfile()
        return runCatching { json.decodeFromString<SpotifySyncProfile>(raw) }
            .getOrDefault(SpotifySyncProfile())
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
