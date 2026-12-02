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
    val service = TinyFishAiService(forceOfflineFallback = true)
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
    val service = TinyFishAiService(forceOfflineFallback = true)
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

  @Test
  fun `jiosaavn artist page parser extracts topSongs and moreSongs without duplicate keys`() {
    val cipher = javax.crypto.Cipher.getInstance("DES/ECB/PKCS5Padding")
    cipher.init(javax.crypto.Cipher.ENCRYPT_MODE, javax.crypto.spec.SecretKeySpec("38346591".toByteArray(), "DES"))
    fun encryptUrl(u: String): String =
      java.util.Base64.getEncoder().encodeToString(cipher.doFinal(u.toByteArray()))

    val url1 = encryptUrl("http://aac.saavncdn.com/111_96.mp4")
    val url2 = encryptUrl("http://aac.saavncdn.com/222_96.mp4")
    val url3 = encryptUrl("http://aac.saavncdn.com/333_96.mp4")

    val json = """
      {
        "topSongs": {
          "songs": [
            {
              "id": "s1",
              "song": "Tum Hi Ho",
              "primary_artists": "Arijit Singh",
              "album": "Aashiqui 2",
              "duration": "262",
              "image": "http://c.saavncdn.com/tumhiho_150x150.jpg",
              "encrypted_media_url": "$url1"
            },
            {
              "id": "s2",
              "song": "Tum Hi Ho Lofi",
              "primary_artists": "Arijit Singh",
              "album": "Lofi Chill",
              "duration": "240",
              "image": "http://c.saavncdn.com/lofi-chill-mix_150x150.jpg",
              "encrypted_media_url": "$url2"
            }
          ]
        },
        "songs": [
          {
            "id": "s3",
            "song": "Channa Mereya",
            "primary_artists": "Arijit Singh",
            "album": "Ae Dil Hai Mushkil",
            "duration": "289",
            "image": "http://c.saavncdn.com/adhm_150x150.jpg",
            "encrypted_media_url": "$url3"
          }
        ]
      }
    """.trimIndent()

    val parsed = com.example.data.remote.JioSaavnHelper.parseArtistPageSongsJson(json)
    assertEquals(2, parsed.size)
    assertEquals("saavn_s1", parsed[0].id)
    assertEquals("saavn_s3", parsed[1].id)
    assertTrue(parsed[0].streamUrl.startsWith("https://"))
    assertTrue(parsed[0].artworkUrl?.contains("500x500") == true)
  }

  @Test
  fun `parseStructuredQueueJson extracts deduplicated AI queue plan from raw and fenced JSON and rejects empty payload`() {
    val service = TinyFishAiService()
    val validJson = """
      Here is your curated queue:
      ```json
      {
        "playlistTitle": "Midnight Rainy Drive",
        "detectedMood": "Moody Romantic",
        "moodSummary": "Soulful Hindi ballads tailored for your late-night drive.",
        "songQueries": [
          "Tum Hi Ho Arijit Singh",
          "Tum Hi Ho (From \"Aashiqui 2\") Arijit Singh",
          "Agar Tum Saath Ho Alka Yagnik",
          "Kun Faya Kun A.R. Rahman"
        ],
        "albumQueries": [
          "Aashiqui 2 Mithoon",
          "Rockstar A.R. Rahman"
        ]
      }
      ```
    """.trimIndent()

    val result = service.parseStructuredQueueJson(validJson, fallbackTitle = "Rainy Drive")
    org.junit.Assert.assertNotNull(result)
    assertEquals("Midnight Rainy Drive", result?.playlistTitle)
    assertEquals("Moody Romantic", result?.detectedMood)
    assertEquals(3, result?.searchQueries?.size)
    assertEquals(2, result?.albumQueries?.size)

    org.junit.Assert.assertNull(service.parseStructuredQueueJson("{}", fallbackTitle = "Empty"))
    org.junit.Assert.assertNull(service.parseStructuredQueueJson("not-json", fallbackTitle = "Bad"))
  }

  @Test
  fun `freemodel voice queue gracefully falls back when FREEMODEL_API_KEY is placeholder`() = runBlocking {
    val service = TinyFishAiService(forceOfflineFallback = true)
    assertFalse(service.hasConfiguredFreeModelKey())
    val plan = service.generateAiQueueFromPrompt("late night romantic hindi drive", emptyList(), 22)
    assertTrue(plan.searchQueries.isNotEmpty())
    assertTrue(plan.playlistTitle.isNotBlank())
  }

  @Test
  fun `findDuplicateArtworkUrls detects shared playlist art across different albums while preserving same-album tracks`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val dao = com.example.data.local.AppDatabase.getInstance(context).musicDao()
    val repo = com.example.data.repository.MusicRepository(context, dao)

    val sharedCover = "https://c.saavncdn.com/shared/random_playlist_500x500.jpg"
    val sameMovieCover = "https://c.saavncdn.com/aashiqui2_500x500.jpg"
    val tracks = listOf(
      Track("t1", "Song One", "Artist A", "Movie One", artworkUrl = sharedCover, streamUrl = "https://example.com/1.mp4"),
      Track("t2", "Song Two", "Artist A", "Movie Two", artworkUrl = sharedCover, streamUrl = "https://example.com/2.mp4"),
      Track("t3", "Tum Hi Ho", "Arijit Singh", "Aashiqui 2", artworkUrl = sameMovieCover, streamUrl = "https://example.com/3.mp4"),
      Track("t4", "Chahun Main Ya Naa", "Arijit Singh", "Aashiqui 2", artworkUrl = sameMovieCover, streamUrl = "https://example.com/4.mp4")
    )

    val duplicates = repo.findDuplicateArtworkUrls(tracks)
    assertTrue(sharedCover in duplicates)
    assertFalse(sameMovieCover in duplicates)
    assertTrue(repo.trackNeedsArtworkVerification(tracks[0], duplicates))
    assertFalse(repo.trackNeedsArtworkVerification(tracks[2], duplicates))
  }
}
