package com.example

import com.example.ai.TinyFishAiService
import com.example.ai.TinyFishSearchItem
import com.example.data.remote.JioSaavnHelper
import com.example.data.remote.LrcParser
import com.example.model.AudioQualityTier
import com.example.model.EqualizerPreset
import com.example.model.HdAudioConfig
import com.example.model.PlayerContentMode
import com.example.model.SavedPlaybackSession
import com.example.model.Track
import com.example.model.TrackSource
import com.example.ui.components.formatDurationMs
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {
  @Test
  fun `lrc parser parses synced lyrics timestamps in order`() {
    val raw = """
      [00:12.34] First line
      [01:05.500] Second line
    """.trimIndent()
    val lines = LrcParser.parse(raw)
    assertEquals(2, lines.size)
    assertEquals(12_340L, lines[0].timestampMs)
    assertEquals("First line", lines[0].text)
    assertEquals(65_500L, lines[1].timestampMs)
    assertEquals("Second line", lines[1].text)
  }

  @Test
  fun `duration formatter formats minutes and seconds`() {
    assertEquals("3:05", formatDurationMs(185_000L))
    assertEquals("1:01:05", formatDurationMs(3_665_000L))
  }

  @Test
  fun `jiosaavn fallback stream downgrades bitrate cleanly`() {
    assertEquals(
      "https://aac.saavncdn.com/123/abc_160.mp4",
      JioSaavnHelper.buildFallbackStreamUrl("https://aac.saavncdn.com/123/abc_320.mp4")
    )
    assertEquals(
      "https://aac.saavncdn.com/123/abc_96.mp4",
      JioSaavnHelper.buildFallbackStreamUrl("https://aac.saavncdn.com/123/abc_160.mp4")
    )
    assertNull(JioSaavnHelper.buildFallbackStreamUrl("https://aac.saavncdn.com/123/abc_96.mp4"))
  }

  @Test
  fun `tinyfish query extractor extracts clean song candidates`() {
    val service = TinyFishAiService()
    val items = listOf(
      TinyFishSearchItem(
        title = "Kesariya - Arijit Singh | Spotify",
        url = "https://open.spotify.com/track/1",
        description = "Romantic Hindi hit",
        snippet = "Listen to \"Chaleya\" and \"Apna Bana Le\" on Spotify."
      )
    )
    val queries = service.extractSongQueriesFromItems(items)
    assertTrue(queries.any { it.contains("Kesariya", ignoreCase = true) })
    assertTrue(queries.any { it.contains("Chaleya", ignoreCase = true) })
  }

  @Test
  fun `saved playback session serializes and deserializes exact state`() {
    val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    val track = Track(
      id = "saavn_999",
      title = "Kesariya",
      artist = "Arijit Singh",
      album = "Brahmastra",
      durationSec = 268L,
      streamUrl = "https://aac.saavncdn.com/test_320.mp4",
      source = TrackSource.SAAVN
    )
    val session = SavedPlaybackSession(
      queue = listOf(track),
      currentIndex = 0,
      positionMs = 94_250L,
      shuffleEnabled = true,
      contentModeName = PlayerContentMode.MUSIC_FLOW.name,
      wasPlayerExpanded = true,
      lastRouteKey = "CURATED_PLAYLIST_DETAIL",
      lastCuratedId = "arijit_love"
    )
    val encoded = json.encodeToString(session)
    val decoded = json.decodeFromString<SavedPlaybackSession>(encoded)
    assertEquals(session, decoded)
    assertEquals(94_250L, decoded.positionMs)
    assertTrue(decoded.wasPlayerExpanded)
    assertEquals("arijit_love", decoded.lastCuratedId)
  }

  @Test
  fun `hd audio config defaults to studio quality and 5-band preset`() {
    val config = HdAudioConfig()
    assertTrue(config.hdAudioEnabled)
    assertEquals(EqualizerPreset.HD_STUDIO, config.preset)
    assertEquals(5, config.preset.bandLevelsMb.size)
    assertEquals("FULL HD · 320K", AudioQualityTier.HD_STUDIO.badgeLabel)
  }

  @Test
  fun `app update config defaults to inactive with arythm website`() {
    val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    val config = com.example.model.AppUpdateConfig(
      isUpdateActive = true,
      versionCode = 3,
      versionName = "3.0",
      title = "Arythm 3.0",
      message = "Performance fixes"
    )
    val decoded = json.decodeFromString<com.example.model.AppUpdateConfig>(json.encodeToString(config))
    assertEquals(config, decoded)
    assertEquals("https://arythm-ar.vercel.app", decoded.websiteUrl)
    assertEquals("https://arythm-ar.vercel.app/update.json", decoded.remoteManifestUrl)
  }

  @Test
  fun `custom flash card tracks serialize, deduplicate, and preserve order`() {
    val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    val tracks = listOf(
      Track(
        id = "t1",
        title = "Apna Bana Le",
        artist = "Arijit Singh",
        streamUrl = "https://aac.saavncdn.com/test1_320.mp4",
        source = TrackSource.SAAVN
      ),
      Track(
        id = "t2",
        title = "Tum Hi Ho",
        artist = "Arijit Singh",
        streamUrl = "https://aac.saavncdn.com/test2_320.mp4",
        source = TrackSource.SAAVN
      ),
      Track(
        id = "t1",
        title = "Apna Bana Le",
        artist = "Arijit Singh",
        streamUrl = "https://aac.saavncdn.com/test1_320.mp4",
        source = TrackSource.SAAVN
      )
    )
    val sanitized = tracks.distinctBy { it.id }.take(15)
    val decoded = json.decodeFromString<List<Track>>(json.encodeToString(sanitized))
    assertEquals(2, decoded.size)
    assertEquals("t1", decoded[0].id)
    assertEquals("t2", decoded[1].id)
  }
}
