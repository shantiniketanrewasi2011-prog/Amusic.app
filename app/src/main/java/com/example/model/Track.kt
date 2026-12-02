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
    val releaseYear: Int = 0,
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
    val albumQueries: List<String> = emptyList(),
    val tracks: List<Track> = emptyList(),
    val albums: List<AlbumCollection> = emptyList()
)

data class SongDnaResult(
    val trackTitle: String,
    val vibeSummary: String,
    val moodTags: List<String>,
    val musicalElements: String,
    val bestMoment: String,
    val similarQueries: List<String>,
    val energyScore: Float = 0.65f,
    val emotionScore: Float = 0.72f,
    val grooveScore: Float = 0.60f,
    val acousticScore: Float = 0.45f,
    val sonicArchetype: String = "Modern Melodic",
    val eraOrOrigin: String = "Contemporary"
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
    val bassMb: Int = 0,
    val midsMb: Int = 0,
    val trebleMb: Int = 0,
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
    val tracks: List<Track> = emptyList(),
    val browseId: String? = null,
    val sourceLabel: String = "Arythm Studio"
)

@Serializable
data class SpotifySyncProfile(
    val isConnected: Boolean = false,
    val connectionMethod: String = "",
    val displayName: String = "",
    val sourceUrl: String = "",
    val customClientId: String = "",
    val accessToken: String = "",
    val refreshToken: String = "",
    val tokenExpiresAtMs: Long = 0L,
    val topArtists: List<String> = emptyList(),
    val topTracks: List<String> = emptyList(),
    val topGenres: List<String> = emptyList(),
    val syncedAtMs: Long = 0L
)

data class SimilarShelf(
    val seedId: String,
    val seedLabel: String,
    val tracks: List<Track> = emptyList()
)

private val parenBracketRegex = Regex("""[\(\[].*?[\)\]]""")
private val dashSuffixRegex = Regex(
    """\s*[-–|:]\s*(?:from\b.*|lofi.*|lo-fi.*|slowed.*|reverb.*|remix.*|unplugged.*|acoustic.*|reprise.*|cover.*|version.*|instrumental.*|radio edit.*|live.*|karaoke.*|revisited.*|mashup.*|title track.*|full song.*|dance mix.*|dj mix.*)$""",
    RegexOption.IGNORE_CASE
)
private val parenVersionRegex = Regex(
    """\s*[\(\[]\s*(?:from\b|lofi|lo-fi|slowed|reverb|remix|unplugged|acoustic|reprise|cover|version|instrumental|radio edit|live|karaoke|male|female|sad|revisited|feat\.?|ft\.?|featuring|mashup|title track|full song|8d|sped up|nightcore).*?[\)\]]""",
    RegexOption.IGNORE_CASE
)
private val trailingFeatRegex = Regex(
    """\s+(?:feat\.?|ft\.?|featuring)\s+.+$""",
    RegexOption.IGNORE_CASE
)
private val trailingUnbracketedNoiseRegex = Regex(
    """\s+(?:slowed\s*(?:&|and|\+|/)?\s*reverb|lofi\s+(?:mix|flip|version|beats?|chill)|lo-fi\s+(?:mix|flip|version|beats?|chill)|dance\s+mix|dj\s+(?:mix|remix)|club\s+mix|party\s+mix|(?:female|male|sad|happy|acoustic|unplugged|reprise|cover|live|dj)\s+version|full\s+(?:song|audio|video)|audio\s+song|video\s+song|title\s+track|lyrical\s+video|lyric\s+video|official\s+(?:video|audio)|8d\s+audio|radio\s+edit|sped\s+up|nightcore(?:\s+mix)?|original\s+motion\s+picture\s+soundtrack|lofi|lo-fi|slowed|reverb|remix|unplugged|reprise|karaoke|instrumental|mashup|jukebox|megamix|8d|ringtone)\s*$""",
    RegexOption.IGNORE_CASE
)
private val trailingDanglingSeparatorRegex = Regex("""[\s&+/–|-]+$""")
private val nonAlphaNumRegex = Regex("""[^a-z0-9]""")

fun cleanTrackDisplayTitle(title: String): String {
    var current = title.trim()
    if (current.isEmpty()) return ""
    current = current
        .replace(parenVersionRegex, "")
        .replace(dashSuffixRegex, "")
        .trim()
    // Repeatedly strip trailing feat credits & unbracketed version noise while preserving >= 1 core word
    repeat(4) {
        val before = current
        val withoutFeat = current.replace(trailingFeatRegex, "").trim()
        if (withoutFeat.any { it.isLetterOrDigit() }) {
            current = withoutFeat
        }
        val withoutNoise = current.replace(trailingUnbracketedNoiseRegex, "").trim()
        if (withoutNoise.any { it.isLetterOrDigit() }) {
            current = withoutNoise
        }
        val withoutSep = current.replace(trailingDanglingSeparatorRegex, "").trim()
        if (withoutSep.any { it.isLetterOrDigit() }) {
            current = withoutSep
        }
        if (current == before) return@repeat
    }
    return current.ifBlank { title.trim() }
}

fun normalizeSongKey(title: String): String {
    val base = cleanTrackDisplayTitle(title)
        .replace(parenBracketRegex, "")
        .trim()
        .lowercase()
    val alphaNum = nonAlphaNumRegex.replace(base, "")
    if (alphaNum.isNotEmpty()) return alphaNum
    return nonAlphaNumRegex.replace(title.lowercase(), "")
}

private val genericArtPatterns = listOf(
    "trending-love-songs",
    "world-music-day",
    "best-of",
    "best_of",
    "hits-of",
    "superhits",
    "super-hits",
    "greatest-hits",
    "all-time-hits",
    "gold-collection",
    "golden-hits",
    "essentials",
    "non-stop",
    "jukebox",
    "mashup",
    "megamix",
    "lofi-chill-mix",
    "lofi-mix",
    "hit-songs",
    "love-songs",
    "sad-songs",
    "party-hits",
    "party-songs",
    "dance-hits",
    "romantic-hits",
    "top-50",
    "top-20",
    "top-100",
    "valentines",
    "monsoon-hits",
    "retro-hits",
    "bollywood-hits",
    "bollywood-unwind",
    "editorial",
    "playlist",
    "compilation",
    "evergreen",
    "anthology",
    "mixtape",
    "/artists/",
    "150x150",
    "50x50",
    "/default.jpg",
    "/default_live.jpg",
    "default_album",
    "default-album",
    "default_cover",
    "default-cover",
    "placeholder"
)

private val genericAlbumNames = listOf(
    "trending love songs",
    "world music day",
    "best of",
    "hits of",
    "greatest hits",
    "all time hits",
    "gold collection",
    "golden hits",
    "superhits",
    "super hits",
    "essentials",
    "non stop",
    "non-stop",
    "jukebox",
    "mashup",
    "megamix",
    "lofi chill",
    "top 50",
    "top 20",
    "top 100",
    "bollywood hits",
    "bollywood unwind",
    "bollywood rewind",
    "hindi hits",
    "punjabi hits",
    "love songs",
    "sad songs",
    "romantic hits",
    "party hits",
    "party songs",
    "dance hits",
    "valentines",
    "monsoon hits",
    "retro hits",
    "evergreen",
    "various artists"
)

private val junkCompilationTitleRegex = Regex(
    """\b(?:mashup|jukebox|megamix|non[- ]?stop|dj\s*(?:mix|remix)|club\s*mix|chillout|best\s+of|hits\s+of|greatest\s+hits|all[- ]?time\s+hits|super\s*hits|gold\s+collection|golden\s+hits|essentials|anthology|top\s+\d+|hit\s+songs|sad\s+songs|love\s+songs|romantic\s+(?:hits|songs)|party\s+(?:hits|songs)|dance\s+(?:hits|songs)|trending\s+(?:hits|songs)|bollywood\s+(?:unwind|rewind|specials)|slowed|reverb|lofi\s+(?:flip|mix)|karaoke|ringtone|whatsapp|status|cover\s+version|unplugged\s+mix|vol\.?\s*\d+|volume\s+\d+|2023|2024|2025|2026)\b""",
    RegexOption.IGNORE_CASE
)

private val genericArtistTokens = setOf(
    "artist",
    "unknown",
    "bollywood",
    "various",
    "artists",
    "feat",
    "featuring",
    "ft",
    "music",
    "official",
    "the",
    "and"
)

private val titleStopWords = setOf(
    "the", "and", "feat", "ft", "from", "song", "version", "audio", "official"
)

fun isJunkCompilationAlbum(title: String, artist: String = ""): Boolean {
    val cleanTitle = title.trim()
    if (cleanTitle.isBlank()) return true
    if (junkCompilationTitleRegex.containsMatchIn(cleanTitle)) return true
    val lowerTitle = cleanTitle.lowercase()
    if (genericAlbumNames.any { lowerTitle.contains(it) }) return true
    val lowerArtist = artist.trim().lowercase()
    if (lowerArtist.contains("mashup") ||
        lowerArtist.contains("dj ") ||
        lowerArtist.contains("jukebox") ||
        lowerArtist == "various artists"
    ) return true
    return false
}

fun isGenericCompilationArtwork(url: String?, album: String = ""): Boolean {
    val cleanUrl = url?.trim().orEmpty()
    if (cleanUrl.isBlank() || cleanUrl.equals("null", ignoreCase = true) || cleanUrl.equals("false", ignoreCase = true)) {
        return true
    }
    val lowerUrl = cleanUrl.lowercase()
    if (genericArtPatterns.any { lowerUrl.contains(it) }) return true
    val lowerAlbum = album.trim().lowercase()
    if (lowerAlbum.isNotBlank() && (genericAlbumNames.any { lowerAlbum.contains(it) } || junkCompilationTitleRegex.containsMatchIn(lowerAlbum))) {
        return true
    }
    return false
}

fun isAuthoritativeMusicArtworkUrl(url: String?): Boolean {
    val clean = url?.trim()?.lowercase().orEmpty()
    if (clean.isBlank()) return false
    return clean.contains("lh3.googleusercontent.com") ||
        clean.contains("ggpht.com") ||
        clean.contains("mzstatic.com")
}

fun artistsShareToken(artistA: String, artistB: String): Boolean {
    val tokensA = artistA.lowercase()
        .split(Regex("[^a-z0-9]+"))
        .filter { it.length >= 2 && it !in genericArtistTokens }
        .toSet()
    val tokensB = artistB.lowercase()
        .split(Regex("[^a-z0-9]+"))
        .filter { it.length >= 2 && it !in genericArtistTokens }
        .toSet()
    if (tokensA.isEmpty() || tokensB.isEmpty()) return false
    return tokensA.any { it in tokensB }
}

fun titlesLooselyMatch(titleA: String, titleB: String): Boolean {
    val keyA = normalizeSongKey(titleA)
    val keyB = normalizeSongKey(titleB)
    if (keyA.isBlank() || keyB.isBlank()) return false
    if (keyA == keyB) return true

    val wordsA = cleanTrackDisplayTitle(titleA)
        .replace(parenBracketRegex, "")
        .lowercase()
        .split(Regex("[^a-z0-9]+"))
        .filter { it.length >= 2 && it !in titleStopWords }
    val wordsB = cleanTrackDisplayTitle(titleB)
        .replace(parenBracketRegex, "")
        .lowercase()
        .split(Regex("[^a-z0-9]+"))
        .filter { it.length >= 2 && it !in titleStopWords }
    if (wordsA.isEmpty() || wordsB.isEmpty()) return false

    val (shorter, longer) = if (wordsA.size <= wordsB.size) wordsA to wordsB.toSet() else wordsB to wordsA.toSet()
    val shorterAlphaLen = shorter.sumOf { it.length }
    return shorter.size >= 2 && shorterAlphaLen >= 7 && shorter.all { it in longer }
}

private val versionNoiseTitleRegex = Regex(
    """\b(?:lofi|lo-fi|slowed|reverb|remix|unplugged|reprise|cover|karaoke|instrumental|8d|sped up|nightcore|mashup|jukebox|megamix|dj|dance mix|club mix|female version|male version|full song|title track|ringtone)\b""",
    RegexOption.IGNORE_CASE
)

fun isVersionNoiseTitle(title: String): Boolean = versionNoiseTitleRegex.containsMatchIn(title)

fun normalizeTrackKey(track: Track): String {
    var baseTitle = cleanTrackDisplayTitle(track.title)
        .replace(parenBracketRegex, "")
        .trim()
    val cleanAlbum = cleanTrackDisplayTitle(track.album)
        .replace(parenBracketRegex, "")
        .trim()
    if (cleanAlbum.isNotBlank() &&
        !cleanAlbum.equals("Bollywood", ignoreCase = true) &&
        !isJunkCompilationAlbum(cleanAlbum, track.artist) &&
        nonAlphaNumRegex.replace(cleanAlbum.lowercase(), "").length >= 4
    ) {
        val titleWords = baseTitle.split(Regex("\\s+")).filter { it.isNotBlank() }
        val albumWords = cleanAlbum.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (albumWords.isNotEmpty() && titleWords.size > albumWords.size) {
            val tailWords = titleWords.takeLast(albumWords.size)
            val tailAlpha = nonAlphaNumRegex.replace(tailWords.joinToString(" ").lowercase(), "")
            val albumAlpha = nonAlphaNumRegex.replace(albumWords.joinToString(" ").lowercase(), "")
            if (tailAlpha.isNotEmpty() && tailAlpha == albumAlpha) {
                val trimmedTitle = titleWords.dropLast(albumWords.size).joinToString(" ").trim()
                if (trimmedTitle.any { it.isLetterOrDigit() }) {
                    baseTitle = cleanTrackDisplayTitle(trimmedTitle)
                }
            }
        }
    }
    return normalizeSongKey(baseTitle)
}

fun deduplicateTracksBySongKey(
    tracks: List<Track>,
    preferredFirst: Track? = null,
    extraExcludedIds: Set<String> = emptySet(),
    extraExcludedKeys: Set<String> = emptySet(),
    extraExcludedTitles: Collection<String> = emptyList()
): List<Track> {
    val seenIds = extraExcludedIds.toMutableSet()
    val seenStreams = HashSet<String>()
    val seenKeys = extraExcludedKeys.toMutableSet()
    val excludedTitleForms = extraExcludedTitles
        .map { it.trim() }
        .filter { it.isNotBlank() }
        .toMutableList()
    preferredFirst?.let {
        val firstKey = normalizeTrackKey(it)
        if (firstKey.isNotEmpty()) seenKeys.add(firstKey)
        excludedTitleForms.add(it.title)
    }

    val result = ArrayList<Track>(tracks.size + 1)
    if (preferredFirst != null) {
        result.add(preferredFirst)
        seenIds.add(preferredFirst.id)
        if (preferredFirst.streamUrl.isNotBlank()) seenStreams.add(preferredFirst.streamUrl)
    }

    // Track index by normalized key so an official studio release can replace an earlier compilation/remix hit in-place
    val indexByKey = HashMap<String, Int>()
    val acceptedCleanedTitles = ArrayList<String>(tracks.size)

    fun isLowPriority(track: Track): Boolean =
        isGenericCompilationArtwork(track.artworkUrl, track.album) ||
            isJunkCompilationAlbum(track.album, track.artist) ||
            isVersionNoiseTitle(track.title)

    fun shouldUpgrade(existing: Track, incoming: Track): Boolean {
        return isLowPriority(existing) && !isLowPriority(incoming)
    }

    for (track in tracks) {
        if (track.id in seenIds) continue
        if (track.streamUrl.isNotBlank() && track.streamUrl in seenStreams) continue

        val key = normalizeTrackKey(track)
        val cleanedTitle = cleanTrackDisplayTitle(track.title)

        // Strict exclusion against seed/upcoming track titles even if album-suffixed or differently tagged
        val matchesExcludedTitle = excludedTitleForms.any { ex ->
            val exKey = normalizeSongKey(ex)
            (key.isNotEmpty() && exKey.isNotEmpty() && key == exKey) ||
                titlesLooselyMatch(cleanedTitle, ex) ||
                titlesLooselyMatch(track.title, ex)
        }
        if (matchesExcludedTitle || (key.isNotEmpty() && key in extraExcludedKeys)) {
            seenIds.add(track.id)
            continue
        }

        if (key.isNotEmpty() && key in seenKeys) {
            val existingIdx = indexByKey[key]
            if (existingIdx != null && shouldUpgrade(result[existingIdx], track)) {
                result[existingIdx] = track
                acceptedCleanedTitles[existingIdx] = cleanedTitle
                seenIds.add(track.id)
                if (track.streamUrl.isNotBlank()) seenStreams.add(track.streamUrl)
            }
            continue
        }

        val looseIdx = acceptedCleanedTitles.indexOfFirst { existingClean ->
            titlesLooselyMatch(cleanedTitle, existingClean)
        }
        if (looseIdx >= 0) {
            if (shouldUpgrade(result[looseIdx], track)) {
                result[looseIdx] = track
                acceptedCleanedTitles[looseIdx] = cleanedTitle
                seenIds.add(track.id)
                if (track.streamUrl.isNotBlank()) seenStreams.add(track.streamUrl)
                if (key.isNotEmpty()) {
                    seenKeys.add(key)
                    indexByKey[key] = looseIdx
                }
            }
            continue
        }

        seenIds.add(track.id)
        if (track.streamUrl.isNotBlank()) seenStreams.add(track.streamUrl)
        if (key.isNotEmpty()) {
            seenKeys.add(key)
            indexByKey[key] = result.size
        }
        acceptedCleanedTitles.add(cleanedTitle)
        result.add(track)
    }
    return result
}

private val releaseYearRegex = Regex("""\b(19\d{2}|20\d{2})\b""")

fun extractReleaseYear(raw: String?): Int {
    if (raw.isNullOrBlank()) return 0
    val match = releaseYearRegex.find(raw.trim()) ?: return 0
    return match.groupValues[1].toIntOrNull()?.takeIf { it in 1940..2035 } ?: 0
}

/**
 * YouTube Music-style freshness ordering: newest/most-updated releases first, older songs below,
 * keeping tie-breaking by playCount and chart order.
 */
fun sortTracksNewestFirst(
    tracks: List<Track>,
    newestCutoffYear: Int = 2022
): List<Track> {
    if (tracks.size <= 1) return tracks
    return tracks
        .withIndex()
        .sortedWith { a, b ->
            val ta = a.value
            val tb = b.value
            val bucketA = when {
                ta.releaseYear >= newestCutoffYear -> 0
                ta.releaseYear == 0 -> 1
                else -> 2
            }
            val bucketB = when {
                tb.releaseYear >= newestCutoffYear -> 0
                tb.releaseYear == 0 -> 1
                else -> 2
            }
            if (bucketA != bucketB) return@sortedWith bucketA.compareTo(bucketB)
            if (ta.releaseYear != tb.releaseYear) {
                return@sortedWith tb.releaseYear.compareTo(ta.releaseYear)
            }
            if (ta.playCount != tb.playCount) {
                return@sortedWith tb.playCount.compareTo(ta.playCount)
            }
            a.index.compareTo(b.index)
        }
        .map { it.value }
}



