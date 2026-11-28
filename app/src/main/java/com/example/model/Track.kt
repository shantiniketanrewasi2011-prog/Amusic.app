package com.example.model

import kotlinx.serialization.Serializable

@Serializable
enum class TrackSource(val label: String) {
    SAAVN("HD · 320K"),
    AUDIUS("HD · STREAM"),
    ITUNES("PREVIEW · 30S"),
    YOUTUBE("VIDEO"),
    LOCAL("LOCAL HD"),
    OFFLINE("OFFLINE · HD")
}

@Serializable
enum class AudioQualityTier(val title: String, val subtitle: String, val badgeLabel: String) {
    HD_STUDIO("Full HD Studio", "320 kbps + 5-band HD DSP + 3D Surround", "FULL HD · 320K"),
    HIGH_320("High Quality 320K", "320 kbps crisp streaming without extra DSP", "HD · 320K"),
    DATA_SAVER("Balanced 160K", "160 kbps data-saving stream", "160K")
}

@Serializable
data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val durationSec: Long = 0L,
    val artworkUrl: String? = null,
    val streamUrl: String,
    val videoUrl: String? = null,
    val youtubeVideoId: String? = null,
    val genre: String = "Bollywood",
    val playCount: Long = 0L,
    val source: TrackSource = TrackSource.ITUNES,
    val localPath: String? = null,
    val isFavorite: Boolean = false,
    val isDownloaded: Boolean = false
)

data class CuratedBollywoodPlaylist(
    val id: String,
    val title: String,
    val subtitle: String,
    val eraLabel: String,
    val artistHighlight: String,
    val searchQuery: String,
    val category: String,
    val tracks: List<Track> = emptyList(),
    val coverUrl: String? = null
)

data class MoodReadingResult(
    val detectedMood: String,
    val moodSummary: String,
    val playlistTitle: String,
    val searchQueries: List<String>,
    val tracks: List<Track> = emptyList(),
    val albums: List<AlbumCollection> = emptyList()
)

data class SongDnaResult(
    val trackTitle: String,
    val vibeSummary: String,
    val moodTags: List<String>,
    val musicalElements: String,
    val bestMoment: String,
    val similarQueries: List<String>
)

enum class PlayerContentMode(val label: String) {
    SONG("Song"),
    VIDEO("Video"),
    MUSIC_FLOW("Music Flow")
}

enum class EqualizerPreset(val title: String, val bandLevelsMb: List<Short>) {
    FLAT("Flat", listOf(0, 0, 0, 0, 0)),
    HD_STUDIO("HD Studio", listOf(350, 200, 150, 350, 450)),
    BASS_BOOST("Bass Boost", listOf(650, 420, 100, 50, 150)),
    BOLLYWOOD_CLUB("Bollywood Club", listOf(480, 260, 0, 320, 480)),
    VOCAL_CLARITY("Vocal Clarity", listOf(-150, 120, 480, 380, 140)),
    SPATIAL_CONCERT("Spatial Concert", listOf(400, 150, 50, 320, 520)),
    LATE_NIGHT("Late Night Lo-Fi", listOf(320, 160, -100, -200, -100))
}

@Serializable
data class HdAudioConfig(
    val hdAudioEnabled: Boolean = true,
    val preset: EqualizerPreset = EqualizerPreset.HD_STUDIO,
    val customBandsMb: List<Int> = emptyList(),
    val useCustomBands: Boolean = false,
    val bassBoostStrength: Int = 350,
    val virtualizerStrength: Int = 300,
    val loudnessGainMb: Int = 350,
    val skipSilence: Boolean = false
)

data class AudioFormatDiagnostics(
    val codec: String = "AAC-LC · 320K HD PCM",
    val sampleRateHz: Int = 48_000,
    val channelCount: Int = 2,
    val bitrateKbps: Int = 320,
    val floatOutputActive: Boolean = false,
    val dspActive: Boolean = true,
    val bandCenterFreqHz: List<Int> = listOf(60, 230, 910, 3600, 14000),
    val bandMinMb: Int = -1500,
    val bandMaxMb: Int = 1500
)

@Serializable
data class SavedPlaybackSession(
    val queue: List<Track> = emptyList(),
    val currentIndex: Int = -1,
    val positionMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val contentModeName: String = PlayerContentMode.SONG.name,
    val wasPlayerExpanded: Boolean = false,
    val lastRouteKey: String = "HOME",
    val lastPlaylistId: Long? = null,
    val lastPlaylistName: String? = null,
    val lastCuratedId: String? = null
)

data class ListenTogetherRoom(
    val roomCode: String = "",
    val username: String = "",
    val isHost: Boolean = true,
    val isConnected: Boolean = false,
    val participants: List<String> = emptyList()
)

data class LyricLine(
    val timestampMs: Long,
    val text: String
)

data class LyricsResult(
    val trackId: String,
    val syncedLines: List<LyricLine>,
    val plainText: String?,
    val isInstrumental: Boolean = false,
    val sourceName: String = "LRCLIB"
)

data class Playlist(
    val id: Long,
    val name: String,
    val description: String,
    val trackCount: Int = 0,
    val coverUrl: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

enum class AppThemeMode(val title: String) {
    SYSTEM("System"),
    DARK("Obsidian Dark"),
    AMOLED("AMOLED Black"),
    LIGHT("Daylight")
}

enum class AccentPalette(val title: String, val hex: Long) {
    ELECTRIC_ROSE("Electric Rose", 0xFFFF4D6D),
    NEON_CYAN("Neon Cyan", 0xFF22D3EE),
    VIOLET_PULSE("Violet Pulse", 0xFFA855F7),
    AMBER_GOLD("Amber Gold", 0xFFFBBF24),
    EMERALD_MINT("Emerald Mint", 0xFF34D399)
}

enum class PlayerStyle(val title: String, val subtitle: String) {
    MATERIAL_YOU("Material You", "Dynamic artwork gradient & crisp cards"),
    VINYL_GLASS("Vinyl Glass", "Spinning vinyl disc & live waveform")
}

enum class CatalogProvider(val title: String, val subtitle: String) {
    ITUNES("Bollywood & Spotify Hits (IN)", "Official Hindi, Punjabi & Global catalog + Music Videos"),
    AUDIUS("Audius Open Stream", "Full-length independent & electronic streams")
}

enum class RepeatModeOption {
    OFF,
    ALL,
    ONE
}

enum class SleepTimerOption(val label: String, val minutes: Int) {
    OFF("Off", 0),
    MIN_15("15 min", 15),
    MIN_30("30 min", 30),
    MIN_45("45 min", 45),
    MIN_60("60 min", 60)
}

data class WrappedStats(
    val totalPlays: Int = 0,
    val totalMinutes: Long = 0L,
    val topArtist: String = "No data yet",
    val topArtistPlays: Int = 0,
    val topTrackTitle: String = "Play a song to start",
    val topTrackArtist: String = "",
    val topTrackArtwork: String? = null,
    val topGenre: String = "Bollywood",
    val personaTitle: String = "Sound Explorer",
    val personaSubtitle: String = "Start streaming Bollywood or local audio to unlock your Arythm Wrapped profile."
)

@Serializable
data class AppUpdateConfig(
    val isUpdateActive: Boolean = false,
    val versionCode: Int = 2,
    val versionName: String = "2.0",
    val title: String = "New Arythm Update Available",
    val message: String = "Faster HD streaming, improved landscape & portrait playback, and fresh visual polish are ready.",
    val websiteUrl: String = "https://arythm-ar.vercel.app",
    val remoteManifestUrl: String = "https://arythm-ar.vercel.app/update.json"
)

data class ActiveUpdateBanner(
    val versionCode: Int,
    val versionName: String,
    val title: String,
    val message: String,
    val updateUrl: String,
    val sourceLabel: String = "New Version"
)

@Serializable
data class AlbumCollection(
    val id: String,
    val title: String,
    val artist: String,
    val artworkUrl: String?,
    val subtitle: String = "Album",
    val year: String = "",
    val tracks: List<Track> = emptyList()
)

data class SimilarShelf(
    val seedId: String,
    val seedLabel: String,
    val tracks: List<Track> = emptyList()
)

