package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.ai.TinyFishAiService
import com.example.data.remote.YouTubeLookupHelper
import com.example.model.AlbumCollection
import com.example.model.Track
import com.example.model.TrackSource
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExampleRobolectricTest {

  @Test
  fun `app name and developer strings match Arythm branding`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    assertEquals("Arythm", context.getString(R.string.app_name))
    assertEquals("Ayush Raj", context.getString(R.string.developer_name))
    assertEquals("https://arythm-ar.vercel.app", context.getString(R.string.official_website_url))
  }

  @Test
  fun `tinyfish automatic similarity engine generates relevant queries without API key`() = runBlocking {
    val service = TinyFishAiService()
    val arijitTrack = Track(
      id = "t1",
      title = "Tum Hi Ho",
      artist = "Arijit Singh",
      album = "Aashiqui 2",
      streamUrl = "https://example.com/audio.mp3",
      source = TrackSource.SAAVN
    )
    val aujlaTrack = Track(
      id = "t2",
      title = "Softly",
      artist = "Karan Aujla",
      album = "Making Memories",
      streamUrl = "https://example.com/audio2.mp3",
      source = TrackSource.SAAVN
    )
    val anuvTrack = Track(
      id = "t3",
      title = "Husn",
      artist = "Anuv Jain",
      album = "Husn",
      streamUrl = "https://example.com/audio3.mp3",
      source = TrackSource.SAAVN
    )

    val arijitRec = service.suggestSimilarMusicAuto(arijitTrack, listOf(arijitTrack), emptyList(), 21)
    assertTrue(arijitRec.songQueries.isNotEmpty())
    assertTrue(arijitRec.albumQueries.isNotEmpty())
    assertTrue(arijitRec.subtitle.contains("Tum Hi Ho"))

    // Verify LRU cache hit stability
    val arijitRecCached = service.suggestSimilarMusicAuto(arijitTrack, listOf(arijitTrack), emptyList(), 21)
    assertEquals(arijitRec, arijitRecCached)

    val aujlaRec = service.suggestSimilarMusicAuto(aujlaTrack, listOf(aujlaTrack), emptyList(), 18)
    assertTrue(aujlaRec.songQueries.any { it.contains("Aujla", ignoreCase = true) || it.contains("Diljit", ignoreCase = true) || it.contains("Shubh", ignoreCase = true) })
    assertTrue(aujlaRec.albumQueries.isNotEmpty())

    val anuvRec = service.suggestSimilarMusicAuto(anuvTrack, listOf(anuvTrack), emptyList(), 14)
    assertTrue(anuvRec.songQueries.isNotEmpty())
    assertTrue(anuvRec.similarArtists.isNotEmpty())
  }

  @Test
  fun `youtube embeddability parser detects playable vs restricted HTML`() {
    val okHtml = """{"playabilityStatus":{"status":"OK","playableInEmbed":true}}"""
    val blockedHtml = """{"playabilityStatus":{"status":"UNPLAYABLE","playableInEmbed":false}}"""
    val unavailableHtml = """<html><body>Video unavailable</body></html>"""

    assertTrue(YouTubeLookupHelper.parseEmbeddableHtml(okHtml))
    assertFalse(YouTubeLookupHelper.parseEmbeddableHtml(blockedHtml))
    assertFalse(YouTubeLookupHelper.parseEmbeddableHtml(unavailableHtml))
    assertFalse(YouTubeLookupHelper.parseEmbeddableHtml(""))
  }

  @Test
  fun `album collection json serialization round trip preserves metadata and tracks`() {
    val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    val track = Track(
      id = "saavn_123",
      title = "Apna Bana Le",
      artist = "Arijit Singh",
      album = "Bhediya",
      durationSec = 261L,
      streamUrl = "https://example.com/apna.mp3",
      source = TrackSource.SAAVN
    )
    val album = AlbumCollection(
      id = "alb_bhediya",
      title = "Bhediya",
      artist = "Sachin-Jigar, Arijit Singh",
      artworkUrl = "https://example.com/art.jpg",
      subtitle = "6 songs · Album",
      year = "2022",
      tracks = listOf(track)
    )
    val encoded = json.encodeToString(album)
    val decoded = json.decodeFromString<AlbumCollection>(encoded)
    assertEquals(album, decoded)
  }

  @Test
  fun `tinyfish music flow generates vibe-tailored queries and respects refreshSalt`() = runBlocking {
    val service = TinyFishAiService()
    val seedTrack = Track(
      id = "t_flow",
      title = "Apna Bana Le",
      artist = "Arijit Singh",
      album = "Bhediya",
      streamUrl = "https://example.com/apna.mp3",
      source = TrackSource.SAAVN
    )

    val autoQueries = service.generateFlowQueries(seedTrack, "Auto Match")
    val energyQueries = service.generateFlowQueries(seedTrack, "Energy Boost")
    val midnightQueries = service.generateFlowQueries(seedTrack, "Midnight Chill")

    assertTrue(autoQueries.isNotEmpty())
    assertTrue(energyQueries.isNotEmpty())
    assertTrue(midnightQueries.isNotEmpty())
    assertTrue(energyQueries != midnightQueries)

    val firstLaunch = service.suggestSimilarMusicAuto(seedTrack, listOf(seedTrack), emptyList(), 10, refreshSalt = 1)
    val nextLaunch = service.suggestSimilarMusicAuto(seedTrack, listOf(seedTrack), emptyList(), 10, refreshSalt = 2)
    assertTrue(firstLaunch.songQueries.isNotEmpty())
    assertTrue(nextLaunch.songQueries.isNotEmpty())
  }
}
