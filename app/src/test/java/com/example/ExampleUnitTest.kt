package com.example

import com.example.ai.TinyFishAiService
import com.example.ai.TinyFishSearchItem
import com.example.data.remote.JioSaavnHelper
import com.example.data.remote.LrcParser
import com.example.model.AlbumCollection
import com.example.model.AudioQualityTier
import com.example.model.EqualizerPreset
import com.example.model.HdAudioConfig
import com.example.model.PlayerContentMode
import com.example.model.SavedPlaybackSession
import com.example.model.Track
import com.example.model.TrackSource
import com.example.model.extractReleaseYear
import com.example.model.sortTracksNewestFirst
import com.example.ui.components.formatDurationMs
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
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

  @Test
  fun `normalizeSongKey unifies versions and movie tags of same song`() {
    val original = com.example.model.normalizeSongKey("Tum Hi Ho")
    val movieTag = com.example.model.normalizeSongKey("Tum Hi Ho (From \"Aashiqui 2\")")
    val lofi = com.example.model.normalizeSongKey("Tum Hi Ho - Lofi Flip")
    val reprise = com.example.model.normalizeSongKey("Tum Hi Ho (Reprise)")
    assertEquals("tumhiho", original)
    assertEquals(original, movieTag)
    assertEquals(original, lofi)
    assertEquals(original, reprise)
  }

  @Test
  fun `deduplicateTracksBySongKey removes duplicate versions and excluded keys`() {
    val seed = Track(
      id = "seed_1",
      title = "Kesariya",
      artist = "Arijit Singh",
      streamUrl = "https://aac.saavncdn.com/seed_320.mp4",
      source = TrackSource.SAAVN
    )
    val candidates = listOf(
      Track(
        id = "dup_1",
        title = "Kesariya (From \"Brahmastra\")",
        artist = "Arijit Singh",
        streamUrl = "https://aac.saavncdn.com/dup_320.mp4",
        source = TrackSource.SAAVN
      ),
      Track(
        id = "other_1",
        title = "Apna Bana Le",
        artist = "Arijit Singh",
        streamUrl = "https://aac.saavncdn.com/other1_320.mp4",
        source = TrackSource.SAAVN
      ),
      Track(
        id = "other_1_lofi",
        title = "Apna Bana Le - Slowed & Reverb",
        artist = "Arijit Singh",
        streamUrl = "https://aac.saavncdn.com/other1lofi_320.mp4",
        source = TrackSource.SAAVN
      ),
      Track(
        id = "excluded_1",
        title = "Chaleya (Reprise)",
        artist = "Arijit Singh",
        streamUrl = "https://aac.saavncdn.com/exc_320.mp4",
        source = TrackSource.SAAVN
      )
    )

    val result = com.example.model.deduplicateTracksBySongKey(
      tracks = candidates,
      preferredFirst = seed,
      extraExcludedKeys = setOf(com.example.model.normalizeSongKey("Chaleya"))
    )

    assertEquals(listOf("seed_1", "other_1"), result.map { it.id })

    val remixFirst = listOf(
      Track(
        id = "lofi_first",
        title = "Kesariya - Lofi Flip",
        artist = "Arijit Singh",
        album = "Trending Love Songs",
        artworkUrl = "https://c.saavncdn.com/editorial/Trending-Love-Songs_500x500.jpg",
        streamUrl = "https://aac.saavncdn.com/lofi_320.mp4",
        source = TrackSource.SAAVN
      ),
      Track(
        id = "official_second",
        title = "Kesariya",
        artist = "Arijit Singh",
        album = "Brahmastra",
        artworkUrl = "https://c.saavncdn.com/191/Brahmastra-Hindi-2022_500x500.jpg",
        streamUrl = "https://aac.saavncdn.com/official_320.mp4",
        source = TrackSource.SAAVN
      )
    )
    val canonicalResult = com.example.model.deduplicateTracksBySongKey(remixFirst)
    assertEquals(listOf("official_second"), canonicalResult.map { it.id })
  }

  @Test
  fun `isGenericCompilationArtwork flags compilation covers and preserves movie covers`() {
    assertTrue(
      com.example.model.isGenericCompilationArtwork(
        url = "https://c.saavncdn.com/editorial/Trending-Love-Songs_500x500.jpg",
        album = "Trending Love Songs"
      )
    )
    assertTrue(
      com.example.model.isGenericCompilationArtwork(
        url = "https://c.saavncdn.com/123/cover_150x150.jpg",
        album = "Aashiqui 2"
      )
    )
    org.junit.Assert.assertFalse(
      com.example.model.isGenericCompilationArtwork(
        url = "https://is1-ssl.mzstatic.com/image/thumb/Music126/v4/aa/bb/cc/600x600bb.jpg",
        album = "Brahmastra"
      )
    )
  }

  @Test
  fun `youtube music search album json parser extracts browseId, square art, artist and year`() {
    val sampleJson = """
      {
        "contents": {
          "tabbedSearchResultsRenderer": {
            "tabs": [{
              "tabRenderer": {
                "content": {
                  "sectionListRenderer": {
                    "contents": [{
                      "musicShelfRenderer": {
                        "contents": [{
                          "musicResponsiveListItemRenderer": {
                            "navigationEndpoint": {
                              "browseEndpoint": { "browseId": "MPREb_abc123" }
                            },
                            "thumbnail": {
                              "musicThumbnailRenderer": {
                                "thumbnail": {
                                  "thumbnails": [
                                    { "url": "https://lh3.googleusercontent.com/art=w120-h120-l90-rj", "width": 120 },
                                    { "url": "https://lh3.googleusercontent.com/art=w226-h226-l90-rj", "width": 226 }
                                  ]
                                }
                              }
                            },
                            "flexColumns": [
                              {
                                "musicResponsiveListItemFlexColumnRenderer": {
                                  "text": { "runs": [{ "text": "Rockstar" }] }
                                }
                              },
                              {
                                "musicResponsiveListItemFlexColumnRenderer": {
                                  "text": { "runs": [{ "text": "Album • A. R. Rahman • 2011" }] }
                                }
                              }
                            ]
                          }
                        }]
                      }
                    }]
                  }
                }
              }
            }]
          }
        }
      }
    """.trimIndent()

    val albums = com.example.data.remote.YouTubeMusicHelper.parseSearchAlbumsJson(sampleJson, limit = 5)
    assertEquals(1, albums.size)
    val album = albums.first()
    assertEquals("ytm_album_MPREb_abc123", album.id)
    assertEquals("MPREb_abc123", album.browseId)
    assertEquals("Rockstar", album.title)
    assertEquals("A. R. Rahman", album.artist)
    assertEquals("2011", album.year)
    assertEquals("Arythm Studio", album.sourceLabel)
    assertEquals("https://lh3.googleusercontent.com/art=w544-h544-l90-rj", album.artworkUrl)
  }

  @Test
  fun `youtube music album tracks json parser extracts deduplicated stubs with videoId and duration`() {
    val sampleJson = """
      {
        "header": {
          "musicResponsiveHeaderRenderer": {
            "subtitle": { "runs": [{ "text": "Album • Pritam • 2022" }] }
          }
        },
        "contents": {
          "twoColumnBrowseResultsRenderer": {
            "secondaryContents": {
              "sectionListRenderer": {
                "contents": [{
                  "musicShelfRenderer": {
                    "contents": [
                      {
                        "musicResponsiveListItemRenderer": {
                          "playlistItemData": { "videoId": "vid_001" },
                          "flexColumns": [
                            { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "Kesariya" }] } } },
                            { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "Arijit Singh • 120M plays" }] } } }
                          ],
                          "fixedColumns": [
                            { "musicResponsiveListItemFixedColumnRenderer": { "text": { "runs": [{ "text": "4:28" }] } } }
                          ]
                        }
                      },
                      {
                        "musicResponsiveListItemRenderer": {
                          "playlistItemData": { "videoId": "vid_002" },
                          "flexColumns": [
                            { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "Kesariya (From \"Brahmastra\")" }] } } },
                            { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "Arijit Singh" }] } } }
                          ],
                          "fixedColumns": [
                            { "musicResponsiveListItemFixedColumnRenderer": { "text": { "runs": [{ "text": "4:28" }] } } }
                          ]
                        }
                      }
                    ]
                  }
                }]
              }
            }
          }
        }
      }
    """.trimIndent()

    val stubs = com.example.data.remote.YouTubeMusicHelper.parseAlbumTracksJson(sampleJson)
    assertEquals(1, stubs.size)
    assertEquals("Kesariya", stubs[0].title)
    assertEquals("Arijit Singh", stubs[0].artist)
    assertEquals(268L, stubs[0].durationSec)
    assertEquals("vid_001", stubs[0].videoId)
  }

  @Test
  fun `album collection deserializes legacy json missing browseId and sourceLabel`() {
    val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    val legacyJson = """
      {
        "id": "album_1",
        "title": "Aashiqui 2",
        "artist": "Mithoon",
        "artworkUrl": "https://example.com/art.jpg",
        "subtitle": "Album · 2013",
        "year": "2013",
        "tracks": []
      }
    """.trimIndent()
    val decoded = json.decodeFromString<com.example.model.AlbumCollection>(legacyJson)
    assertEquals("album_1", decoded.id)
    assertNull(decoded.browseId)
    assertEquals("Arythm Studio", decoded.sourceLabel)
  }

  @Test
  fun `isJunkCompilationAlbum rejects mashup and year-spam compilations while allowing official albums`() {
    assertTrue(com.example.model.isJunkCompilationAlbum("Bollywood Mashup 2025", "DJ Remix"))
    assertTrue(com.example.model.isJunkCompilationAlbum("Romantic Hits 2024", "Various Artists"))
    assertTrue(com.example.model.isJunkCompilationAlbum("Non-Stop Jukebox Hits", "T-Series"))
    assertTrue(com.example.model.isJunkCompilationAlbum("Top 50 Sad Songs", "Compilation"))

    org.junit.Assert.assertFalse(com.example.model.isJunkCompilationAlbum("Rockstar", "A.R. Rahman"))
    org.junit.Assert.assertFalse(com.example.model.isJunkCompilationAlbum("After Hours", "The Weeknd"))
    org.junit.Assert.assertFalse(com.example.model.isJunkCompilationAlbum("Aashiqui 2", "Mithoon"))
    org.junit.Assert.assertFalse(com.example.model.isJunkCompilationAlbum("1942: A Love Story", "R. D. Burman"))
  }

  @Test
  fun `youtube music song metadata parser syncs official artwork album and skips mashup or wrong artist`() {
    val sampleJson = """
      {
        "contents": {
          "tabbedSearchResultsRenderer": {
            "tabs": [{
              "tabRenderer": {
                "content": {
                  "sectionListRenderer": {
                    "contents": [{
                      "musicShelfRenderer": {
                        "contents": [
                          {
                            "musicResponsiveListItemRenderer": {
                              "playlistItemData": { "videoId": "bad_mashup" },
                              "thumbnail": {
                                "musicThumbnailRenderer": {
                                  "thumbnail": {
                                    "thumbnails": [
                                      { "url": "https://lh3.googleusercontent.com/mashup=w120-h120-l90-rj" }
                                    ]
                                  }
                                }
                              },
                              "flexColumns": [
                                { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "Blinding Lights Mashup" }] } } },
                                { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "DJ Unknown • Trending 2025" }] } } }
                              ]
                            }
                          },
                          {
                            "musicResponsiveListItemRenderer": {
                              "playlistItemData": { "videoId": "official_wknd" },
                              "thumbnail": {
                                "musicThumbnailRenderer": {
                                  "thumbnail": {
                                    "thumbnails": [
                                      { "url": "https://lh3.googleusercontent.com/afterhours=w226-h226-l90-rj" }
                                    ]
                                  }
                                }
                              },
                              "flexColumns": [
                                { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "Blinding Lights" }] } } },
                                { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "The Weeknd • After Hours • 4B plays" }] } } }
                              ]
                            }
                          }
                        ]
                      }
                    }]
                  }
                }
              }
            }]
          }
        }
      }
    """.trimIndent()

    val match = com.example.data.remote.YouTubeMusicHelper.parseSongMetadataJson(
      rawJson = sampleJson,
      targetTitle = "Blinding Lights",
      targetArtist = "The Weeknd"
    )
    org.junit.Assert.assertNotNull(match)
    assertEquals("After Hours", match?.album)
    assertEquals("official_wknd", match?.videoId)
    assertEquals("https://lh3.googleusercontent.com/afterhours=w544-h544-l90-rj", match?.artworkUrl)
  }

  @Test
  fun `youtube music album parser skips mashup 2025 spam and parses two-row official album`() {
    val sampleJson = """
      {
        "contents": {
          "musicResponsiveListItemRenderer": {
            "navigationEndpoint": { "browseEndpoint": { "browseId": "MPREb_spam2025" } },
            "thumbnail": {
              "musicThumbnailRenderer": {
                "thumbnail": { "thumbnails": [{ "url": "https://lh3.googleusercontent.com/spam=w226-h226-l90-rj" }] }
              }
            },
            "flexColumns": [
              { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "Romantic Mashup 2025" }] } } },
              { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "Album • Various Artists • 2025" }] } } }
            ]
          },
          "musicTwoRowItemRenderer": {
            "navigationEndpoint": { "browseEndpoint": { "browseId": "MPREb_currents" } },
            "thumbnailRenderer": {
              "musicThumbnailRenderer": {
                "thumbnail": { "thumbnails": [{ "url": "https://lh3.googleusercontent.com/currents=w226-h226-l90-rj" }] }
              }
            },
            "title": { "runs": [{ "text": "Currents" }] },
            "subtitle": { "runs": [{ "text": "Album • Tame Impala • 2015" }] }
          }
        }
      }
    """.trimIndent()

    val albums = com.example.data.remote.YouTubeMusicHelper.parseSearchAlbumsJson(sampleJson, limit = 5)
    assertEquals(1, albums.size)
    assertEquals("Currents", albums.first().title)
    assertEquals("Tame Impala", albums.first().artist)
    assertEquals("2015", albums.first().year)
  }

  @Test
  fun `tinyfish mood reader and radio respect non-bollywood moods and global tracks`() = kotlinx.coroutines.runBlocking {
    val service = TinyFishAiService()
    val mood = service.readListenerMood(
      userMoodPrompt = "Deep focus instrumental calm",
      recentTracks = emptyList(),
      hourOfDay = 14
    )
    assertTrue(mood.searchQueries.none { it.contains("bollywood", ignoreCase = true) })
    assertTrue(mood.albumQueries.isNotEmpty())
    assertTrue(mood.albumQueries.none { it.contains("bollywood", ignoreCase = true) })

    val globalSeed = Track(
      id = "wknd_1",
      title = "Blinding Lights",
      artist = "The Weeknd",
      album = "After Hours",
      genre = "Synth-Pop",
      streamUrl = "https://example.com/stream.mp4",
      source = TrackSource.ITUNES
    )
    val radioQueries = service.generateRadioQueries(globalSeed)
    assertTrue(radioQueries.isNotEmpty())
    assertTrue(radioQueries.none { it.contains("bollywood", ignoreCase = true) })
  }

  @Test
  fun `tinyfish song dna classifies global synth-pop, indie rock, and south asian tracks with sonic scores and excludes seed`() = kotlinx.coroutines.runBlocking {
    val service = TinyFishAiService()

    val synthSeed = Track(
      id = "wknd_bl",
      title = "Blinding Lights",
      artist = "The Weeknd",
      album = "After Hours",
      genre = "Synth-Pop",
      durationSec = 200L,
      streamUrl = "https://example.com/bl.mp4",
      source = TrackSource.ITUNES
    )
    val synthDna = service.analyzeSongDna(synthSeed)
    assertTrue(synthDna.moodTags.contains("Synth & Pop"))
    assertEquals("Nocturnal Synth-Pop", synthDna.sonicArchetype)
    assertTrue(synthDna.energyScore > 0.65f)
    assertTrue(synthDna.grooveScore > 0.7f)
    assertTrue(synthDna.similarQueries.isNotEmpty())
    assertTrue(synthDna.similarQueries.none { it.contains("Blinding Lights", ignoreCase = true) })

    val rockSeed = Track(
      id = "am_1",
      title = "Do I Wanna Know",
      artist = "Arctic Monkeys",
      album = "AM",
      genre = "Indie Rock",
      durationSec = 272L,
      streamUrl = "https://example.com/am.mp4",
      source = TrackSource.ITUNES
    )
    val rockDna = service.analyzeSongDna(rockSeed)
    assertTrue(rockDna.moodTags.contains("Indie & Rock"))
    assertEquals("Indie & Guitar Horizon", rockDna.sonicArchetype)
    assertTrue(rockDna.similarQueries.none { it.contains("Do I Wanna Know", ignoreCase = true) })

    val desiAcoustic = Track(
      id = "anuv_1",
      title = "Husn",
      artist = "Anuv Jain",
      album = "Husn",
      genre = "Hindi Indie",
      durationSec = 217L,
      streamUrl = "https://example.com/husn.mp4",
      source = TrackSource.SAAVN
    )
    val acousticDna = service.analyzeSongDna(desiAcoustic)
    assertTrue(acousticDna.moodTags.contains("Warm Acoustic"))
    assertTrue(acousticDna.acousticScore >= 0.8f)
    assertTrue(acousticDna.emotionScore >= 0.75f)
    assertTrue(acousticDna.similarQueries.none {
      com.example.model.normalizeSongKey(it) == com.example.model.normalizeSongKey("Husn")
    })
  }

  @Test
  fun `artistsShareToken rejects blank or generic tokens and matches real artist names`() {
    org.junit.Assert.assertFalse(com.example.model.artistsShareToken("", "Arijit Singh"))
    org.junit.Assert.assertFalse(com.example.model.artistsShareToken("Bollywood Artist", "Unknown"))
    org.junit.Assert.assertFalse(com.example.model.artistsShareToken("Justin Bieber", "The Kid LAROI"))
    assertTrue(com.example.model.artistsShareToken("Arijit Singh, Pritam", "Arijit Singh"))
    assertTrue(com.example.model.artistsShareToken("The Weeknd", "Weeknd"))
  }

  @Test
  fun `titlesLooselyMatch allows multi-word variants while rejecting short substrings`() {
    assertTrue(com.example.model.titlesLooselyMatch("Tum Hi Ho", "Tum Hi Ho (From \"Aashiqui 2\")"))
    assertTrue(com.example.model.titlesLooselyMatch("Apna Bana Le", "Apna Bana Le Bhediya"))
    org.junit.Assert.assertFalse(com.example.model.titlesLooselyMatch("Dard", "Dard-e-Disco"))
    org.junit.Assert.assertFalse(com.example.model.titlesLooselyMatch("Stay", "Stay With Me"))
  }

  @Test
  fun `youtube music song metadata parser rejects wrong artist, video shelf, and ytimg 16by9 thumbs`() {
    val sampleJson = """
      {
        "contents": {
          "tabbedSearchResultsRenderer": {
            "tabs": [{
              "tabRenderer": {
                "content": {
                  "sectionListRenderer": {
                    "contents": [
                      {
                        "musicShelfRenderer": {
                          "title": { "runs": [{ "text": "Videos" }] },
                          "contents": [
                            {
                              "musicResponsiveListItemRenderer": {
                                "playlistItemData": { "videoId": "yt_vid_16x9" },
                                "thumbnail": {
                                  "musicThumbnailRenderer": {
                                    "thumbnail": {
                                      "thumbnails": [
                                        { "url": "https://i.ytimg.com/vi/abc/hqdefault.jpg", "width": 480, "height": 360 }
                                      ]
                                    }
                                  }
                                },
                                "flexColumns": [
                                  { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "Stay" }] } } },
                                  { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "The Kid LAROI & Justin Bieber • 1B views" }] } } }
                                ]
                              }
                            }
                          ]
                        }
                      },
                      {
                        "musicShelfRenderer": {
                          "title": { "runs": [{ "text": "Songs" }] },
                          "contents": [
                            {
                              "musicResponsiveListItemRenderer": {
                                "playlistItemData": { "videoId": "wrong_artist_stay" },
                                "thumbnail": {
                                  "musicThumbnailRenderer": {
                                    "thumbnail": {
                                      "thumbnails": [
                                        { "url": "https://lh3.googleusercontent.com/wrong_stay=w226-h226-l90-rj", "width": 226, "height": 226 }
                                      ]
                                    }
                                  }
                                },
                                "flexColumns": [
                                  { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "Stay" }] } } },
                                  { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "Rihanna • Unapologetic" }] } } }
                                ]
                              }
                            },
                            {
                              "musicResponsiveListItemRenderer": {
                                "playlistItemData": { "videoId": "short_substr_dard" },
                                "thumbnail": {
                                  "musicThumbnailRenderer": {
                                    "thumbnail": {
                                      "thumbnails": [
                                        { "url": "https://lh3.googleusercontent.com/dard_e_disco=w226-h226-l90-rj", "width": 226, "height": 226 }
                                      ]
                                    }
                                  }
                                },
                                "flexColumns": [
                                  { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "Dard-e-Disco" }] } } },
                                  { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "Justin Bieber • Om Shanti Om" }] } } }
                                ]
                              }
                            }
                          ]
                        }
                      }
                    ]
                  }
                }
              }
            }]
          }
        }
      }
    """.trimIndent()

    // Same title ("Stay") by Rihanna must NOT match Justin Bieber, and the "Videos" shelf i.ytimg entry must be skipped
    val stayMismatch = com.example.data.remote.YouTubeMusicHelper.parseSongMetadataJson(
      rawJson = sampleJson,
      targetTitle = "Stay",
      targetArtist = "Justin Bieber"
    )
    assertNull(stayMismatch)

    // Short substring ("Dard" vs "Dard-e-Disco") must NOT match even with same artist token
    val shortSubMismatch = com.example.data.remote.YouTubeMusicHelper.parseSongMetadataJson(
      rawJson = sampleJson,
      targetTitle = "Dard",
      targetArtist = "Justin Bieber"
    )
    assertNull(shortSubMismatch)
  }

  @Test
  fun `unbracketed and album-suffixed variants collapse cleanly without false positives`() {
    assertEquals("kesariya", com.example.model.normalizeSongKey("Kesariya Lofi"))
    assertEquals("kesariya", com.example.model.normalizeSongKey("Kesariya Slowed & Reverb"))
    assertEquals("kesariya", com.example.model.normalizeSongKey("Kesariya Dance Mix"))
    assertEquals("kesariya", com.example.model.normalizeSongKey("Kesariya Female Version"))
    assertEquals("kesariya", com.example.model.normalizeSongKey("Kesariya Full Song"))
    assertEquals("kesariya", com.example.model.normalizeSongKey("Kesariya Feat. Pritam"))
    assertEquals("kesariyabalam", com.example.model.normalizeSongKey("Kesariya Balam"))
    assertEquals("lovesong", com.example.model.normalizeSongKey("Love Song"))

    val albumTagged = Track(
      id = "t_alb",
      title = "Kesariya Brahmastra",
      artist = "Arijit Singh",
      album = "Brahmastra",
      streamUrl = "https://example.com/k_alb.mp4",
      source = TrackSource.SAAVN
    )
    assertEquals("kesariya", com.example.model.normalizeTrackKey(albumTagged))

    val titleTrack = Track(
      id = "t_tt",
      title = "Ae Dil Hai Mushkil",
      artist = "Arijit Singh",
      album = "Ae Dil Hai Mushkil",
      streamUrl = "https://example.com/adhm.mp4",
      source = TrackSource.SAAVN
    )
    assertEquals("aedilhaimushkil", com.example.model.normalizeTrackKey(titleTrack))
  }

  @Test
  fun `deduplicateTracksBySongKey collapses 10 variants and excludes played seed song`() {
    val seed = Track(
      id = "seed_1",
      title = "Kesariya",
      artist = "Arijit Singh",
      album = "Brahmastra",
      artworkUrl = "https://c.saavncdn.com/brahmastra_500x500.jpg",
      streamUrl = "https://example.com/seed.mp4",
      source = TrackSource.SAAVN
    )
    val candidates = listOf(
      Track("k1", "Kesariya Lofi", "Arijit Singh", "Lofi", artworkUrl = "https://example.com/a1.jpg", streamUrl = "https://example.com/1.mp4", source = TrackSource.SAAVN),
      Track("k2", "Kesariya Slowed & Reverb", "Arijit Singh", "Bollywood", artworkUrl = "https://example.com/a2.jpg", streamUrl = "https://example.com/2.mp4", source = TrackSource.SAAVN),
      Track("k3", "Kesariya Dance Mix", "DJ Mix", "DJ Mix", artworkUrl = "https://example.com/a3.jpg", streamUrl = "https://example.com/3.mp4", source = TrackSource.SAAVN),
      Track("k4", "Kesariya Brahmastra", "Arijit Singh", "Brahmastra", artworkUrl = "https://example.com/a4.jpg", streamUrl = "https://example.com/4.mp4", source = TrackSource.SAAVN),
      Track("k5", "Kesariya (From \"Brahmastra\")", "Arijit Singh", "Brahmastra", artworkUrl = "https://example.com/a5.jpg", streamUrl = "https://example.com/5.mp4", source = TrackSource.SAAVN),
      Track("other_1", "Apna Bana Le (Remix)", "Arijit Singh", "DJ Remix", artworkUrl = "https://example.com/remix.jpg", streamUrl = "https://example.com/r1.mp4", source = TrackSource.SAAVN),
      Track("other_2", "Apna Bana Le", "Arijit Singh", "Bhediya", artworkUrl = "https://c.saavncdn.com/bhediya_500x500.jpg", streamUrl = "https://example.com/o2.mp4", source = TrackSource.SAAVN),
      Track("other_3", "Shayad", "Arijit Singh", "Love Aaj Kal", artworkUrl = "https://c.saavncdn.com/lak_500x500.jpg", streamUrl = "https://example.com/o3.mp4", source = TrackSource.SAAVN)
    )

    val dedupedForQueue = com.example.model.deduplicateTracksBySongKey(
      tracks = candidates,
      extraExcludedIds = setOf(seed.id),
      extraExcludedKeys = setOf(com.example.model.normalizeTrackKey(seed)),
      extraExcludedTitles = listOf(seed.title)
    )

    // None of the 5 Kesariya variants remain, and Apna Bana Le Remix is upgraded to official Bhediya studio track
    assertEquals(2, dedupedForQueue.size)
    assertEquals("other_2", dedupedForQueue[0].id)
    assertEquals("other_3", dedupedForQueue[1].id)
  }

  @Test
  fun `expanded junk compilation album and artwork detection catches playlist covers but keeps studio albums`() {
    assertTrue(com.example.model.isJunkCompilationAlbum("Arijit Singh Essentials", "Arijit Singh"))
    assertTrue(com.example.model.isJunkCompilationAlbum("All Time Romantic Hits", "Various Artists"))
    assertTrue(com.example.model.isJunkCompilationAlbum("Golden Hits Vol. 2", "Kumar Sanu"))
    assertTrue(com.example.model.isJunkCompilationAlbum("Bollywood Unwind Collection", "T-Series"))
    assertTrue(
      com.example.model.isGenericCompilationArtwork(
        url = "https://c.saavncdn.com/editorial/best-of-arijit_500x500.jpg",
        album = "Best Of Arijit"
      )
    )

    org.junit.Assert.assertFalse(com.example.model.isJunkCompilationAlbum("Brahmastra", "Pritam"))
    org.junit.Assert.assertFalse(com.example.model.isJunkCompilationAlbum("Making Memories", "Karan Aujla"))
    org.junit.Assert.assertFalse(
      com.example.model.isGenericCompilationArtwork(
        url = "https://c.saavncdn.com/191/Brahmastra-Hindi-2022_500x500.jpg",
        album = "Brahmastra"
      )
    )
    org.junit.Assert.assertFalse(
      com.example.model.isGenericCompilationArtwork(
        url = "https://i.ytimg.com/vi/abc12345678/hqdefault.jpg",
        album = ""
      )
    )
    assertTrue(
      com.example.model.isGenericCompilationArtwork(
        url = "https://c.saavncdn.com/artists/Arijit_Singh_500x500.jpg",
        album = "Aashiqui 2"
      )
    )
    assertTrue(
      com.example.model.isGenericCompilationArtwork(
        url = "https://c.saavncdn.com/static/default.jpg",
        album = "Single"
      )
    )
    assertTrue(com.example.model.isAuthoritativeMusicArtworkUrl("https://lh3.googleusercontent.com/abc=w544-h544-l90-rj"))
    assertTrue(com.example.model.isAuthoritativeMusicArtworkUrl("https://is1-ssl.mzstatic.com/image/thumb/600x600bb.jpg"))
    org.junit.Assert.assertFalse(com.example.model.isAuthoritativeMusicArtworkUrl("https://c.saavncdn.com/191/Brahmastra_500x500.jpg"))
  }

  @Test
  fun `youtube music parser supports top result card and multi-artist token matching`() {
    val topCardJson = """
      {
        "contents": {
          "tabbedSearchResultsRenderer": {
            "tabs": [{
              "tabRenderer": {
                "content": {
                  "sectionListRenderer": {
                    "contents": [
                      {
                        "musicCardShelfRenderer": {
                          "title": { "runs": [{ "text": "Tum Hi Ho" }] },
                          "subtitle": { "runs": [{ "text": "Song • Arijit Singh • Aashiqui 2 • 4:22" }] },
                          "thumbnail": {
                            "musicThumbnailRenderer": {
                              "thumbnail": {
                                "thumbnails": [
                                  { "url": "https://lh3.googleusercontent.com/tumhiho_sq=w226-h226-l90-rj", "width": 226, "height": 226 }
                                ]
                              }
                            }
                          },
                          "onTap": {
                            "watchEndpoint": { "videoId": "IJq0yyWug1k" }
                          }
                        }
                      }
                    ]
                  }
                }
              }
            }]
          }
        }
      }
    """.trimIndent()

    val match = com.example.data.remote.YouTubeMusicHelper.parseSongMetadataJson(
      rawJson = topCardJson,
      targetTitle = "Tum Hi Ho",
      targetArtist = "Mithoon, Arijit Singh",
      includeTopResult = true
    )
    org.junit.Assert.assertNotNull(match)
    assertEquals("Aashiqui 2", match?.album)
    assertEquals("IJq0yyWug1k", match?.videoId)
    assertEquals("https://lh3.googleusercontent.com/tumhiho_sq=w544-h544-l90-rj", match?.artworkUrl)
  }

  @Test
  fun `youtube watch search parser prefers topic and official channels and filters remix noise`() {
    val fakeHtml = """
      <html><head></head><body>
      <script>
      var ytInitialData = {
        "contents": {
          "twoColumnSearchResultsRenderer": {
            "primaryContents": {
              "sectionListRenderer": {
                "contents": [{
                  "itemSectionRenderer": {
                    "contents": [
                      {
                        "videoRenderer": {
                          "videoId": "remix999999",
                          "title": { "runs": [{ "text": "Kesariya Mashup Lofi Reaction" }] },
                          "ownerText": { "runs": [{ "text": "DJ Random" }] },
                          "lengthText": { "simpleText": "3:15" }
                        }
                      },
                      {
                        "videoRenderer": {
                          "videoId": "wrong000000",
                          "title": { "runs": [{ "text": "Shayad" }] },
                          "ownerText": { "runs": [{ "text": "Random Creator" }] },
                          "lengthText": { "simpleText": "4:00" }
                        }
                      },
                      {
                        "videoRenderer": {
                          "videoId": "BddP6PYo2gs",
                          "title": { "runs": [{ "text": "Kesariya" }] },
                          "ownerText": { "runs": [{ "text": "Arijit Singh - Topic" }] },
                          "lengthText": { "simpleText": "4:28" }
                        }
                      }
                    ]
                  }
                }]
              }
            }
          }
        }
      };
      </script>
      </body></html>
    """.trimIndent()

    val match = com.example.data.remote.YouTubeLookupHelper.parseSongThumbnailHtml(
      html = fakeHtml,
      targetTitle = "Kesariya",
      targetArtist = "Pritam, Arijit Singh"
    )
    org.junit.Assert.assertNotNull(match)
    assertEquals("BddP6PYo2gs", match?.videoId)
    assertEquals("https://i.ytimg.com/vi/BddP6PYo2gs/hqdefault.jpg", match?.thumbnailUrl)
    assertEquals(268L, match?.durationSec)
  }

  @Test
  fun `youtube music browse album parser extracts nested MPREb and OLAK5uy browseIds from twoRow, flexColumns, and menu`() {
    val browseJson = """
      {
        "contents": {
          "singleColumnBrowseResultsRenderer": {
            "tabs": [{
              "tabRenderer": {
                "content": {
                  "sectionListRenderer": {
                    "contents": [{
                      "musicCarouselShelfRenderer": {
                        "contents": [
                          {
                            "musicTwoRowItemRenderer": {
                              "title": {
                                "runs": [{
                                  "text": "Making Memories",
                                  "navigationEndpoint": { "browseEndpoint": { "browseId": "MPREb_makingmem" } }
                                }]
                              },
                              "subtitle": { "runs": [{ "text": "Album • Karan Aujla • 2023" }] },
                              "thumbnailRenderer": {
                                "musicThumbnailRenderer": {
                                  "thumbnail": {
                                    "thumbnails": [
                                      { "url": "https://lh3.googleusercontent.com/makingmem=w226-h226-l90-rj", "width": 226 }
                                    ]
                                  }
                                }
                              }
                            }
                          },
                          {
                            "musicResponsiveListItemRenderer": {
                              "flexColumns": [
                                {
                                  "musicResponsiveListItemFlexColumnRenderer": {
                                    "text": {
                                      "runs": [{
                                        "text": "Moosetape",
                                        "navigationEndpoint": { "browseEndpoint": { "browseId": "OLAK5uy_moosetape" } }
                                      }]
                                    }
                                  }
                                },
                                {
                                  "musicResponsiveListItemFlexColumnRenderer": {
                                    "text": { "runs": [{ "text": "Album • Sidhu Moose Wala • 2021" }] }
                                  }
                                }
                              ],
                              "thumbnail": {
                                "musicThumbnailRenderer": {
                                  "thumbnail": {
                                    "thumbnails": [
                                      { "url": "https://lh3.googleusercontent.com/moosetape=w226-h226-l90-rj", "width": 226 }
                                    ]
                                  }
                                }
                              }
                            }
                          }
                        ]
                      }
                    }]
                  }
                }
              }
            }]
          }
        }
      }
    """.trimIndent()

    val albums = com.example.data.remote.YouTubeMusicHelper.parseSearchAlbumsJson(browseJson, limit = 10)
    assertEquals(2, albums.size)
    assertEquals("Moosetape", albums[0].title)
    assertEquals("OLAK5uy_moosetape", albums[0].browseId)
    assertEquals("Sidhu Moose Wala", albums[0].artist)
    assertEquals("2021", albums[0].year)

    assertEquals("Making Memories", albums[1].title)
    assertEquals("MPREb_makingmem", albums[1].browseId)
    assertEquals("Karan Aujla", albums[1].artist)
    assertEquals("2023", albums[1].year)
  }

  @Test
  fun `youtube music up next parser filters current videoId, remix noise, and deduplicates candidates`() {
    val upNextJson = """
      {
        "contents": {
          "singleColumnMusicWatchNextResultsRenderer": {
            "tabbedRenderer": {
              "watchNextTabbedResultsRenderer": {
                "tabs": [{
                  "tabRenderer": {
                    "content": {
                      "musicQueueRenderer": {
                        "content": {
                          "playlistPanelRenderer": {
                            "contents": [
                              {
                                "playlistPanelVideoRenderer": {
                                  "videoId": "seedVid1234",
                                  "title": { "runs": [{ "text": "Softly" }] },
                                  "longBylineText": { "runs": [{ "text": "Karan Aujla • Making Memories • 2:35" }] }
                                }
                              },
                              {
                                "playlistPanelVideoRenderer": {
                                  "videoId": "noiseVid001",
                                  "title": { "runs": [{ "text": "Admirin' You (Slowed & Reverb Mashup)" }] },
                                  "longBylineText": { "runs": [{ "text": "DJ Unknown • 3:10" }] }
                                }
                              },
                              {
                                "playlistPanelVideoRenderer": {
                                  "videoId": "nextVid0001",
                                  "title": { "runs": [{ "text": "Admirin' You (feat. Preston Pablo)" }] },
                                  "longBylineText": { "runs": [{ "text": "Karan Aujla • Making Memories • 3:34" }] }
                                }
                              },
                              {
                                "playlistPanelVideoRenderer": {
                                  "videoId": "nextVid0002",
                                  "title": { "runs": [{ "text": "Admirin' You" }] },
                                  "shortBylineText": { "runs": [{ "text": "Karan Aujla" }] }
                                }
                              },
                              {
                                "playlistPanelVideoRenderer": {
                                  "videoId": "nextVid0003",
                                  "title": { "runs": [{ "text": "52 Bars" }] },
                                  "longBylineText": { "runs": [{ "text": "Karan Aujla • Four You • 3:34" }] }
                                }
                              }
                            ]
                          }
                        }
                      }
                    }
                  }
                }]
              }
            }
          }
        }
      }
    """.trimIndent()

    val queries = com.example.data.remote.YouTubeMusicHelper.parseUpNextRecommendationsJson(
      rawJson = upNextJson,
      currentVideoId = "seedVid1234",
      limit = 8
    )
    assertEquals(2, queries.size)
    assertTrue(queries[0].contains("Admirin", ignoreCase = true))
    assertTrue(queries[0].contains("Karan Aujla", ignoreCase = true))
    assertTrue(queries[1].contains("52 Bars", ignoreCase = true))
  }

  @Test
  fun `ai radio and regional flows exclude played titles and personalize from listening history`() = kotlinx.coroutines.runBlocking {
    val service = TinyFishAiService()
    val punjabiSeed = Track(
      id = "ka_softly",
      title = "Softly",
      artist = "Karan Aujla",
      album = "Making Memories",
      genre = "Punjabi",
      streamUrl = "https://example.com/softly.mp4",
      source = TrackSource.SAAVN
    )

    val haryanviFlow = service.generateFlowQueries(
      seedTrack = punjabiSeed,
      vibeTag = "Haryanvi",
      excludeTitles = listOf("52 Gaj Ka Daman", "Softly")
    )
    assertTrue(haryanviFlow.isNotEmpty())
    assertTrue(haryanviFlow.none { it.contains("52 Gaj Ka Daman", ignoreCase = true) })
    assertTrue(haryanviFlow.none { it.contains("Softly", ignoreCase = true) })

    val bhojpuriFlow = service.generateFlowQueries(
      seedTrack = punjabiSeed,
      vibeTag = "Bhojpuri",
      excludeTitles = listOf("Lollypop Lagelu")
    )
    assertTrue(bhojpuriFlow.isNotEmpty())
    assertTrue(bhojpuriFlow.none { it.contains("Lollypop Lagelu", ignoreCase = true) })

    val taste = service.suggestSimilarMusicAuto(
      currentTrack = null,
      recentHistory = listOf(punjabiSeed),
      favorites = emptyList(),
      hourOfDay = 21
    )
    assertTrue(taste.songQueries.isNotEmpty())
    assertTrue(taste.albumQueries.isNotEmpty())
    assertTrue(taste.similarArtists.any { it.contains("Karan Aujla", ignoreCase = true) })
  }

  @Test
  fun `release year extractor and newest-first freshness sorter rank 2024-2026 songs before classics`() {
    assertEquals(2025, extractReleaseYear("2025-11-14T08:00:00Z"))
    assertEquals(2024, extractReleaseYear("2024"))
    assertEquals(0, extractReleaseYear("invalid"))

    val oldClassic = Track(
      id = "t_old",
      title = "Pehla Nasha",
      artist = "Udit Narayan",
      releaseYear = 1992,
      playCount = 5_000_000L,
      streamUrl = "https://example.com/old.mp4",
      source = TrackSource.SAAVN
    )
    val midTrack = Track(
      id = "t_mid",
      title = "Tum Hi Ho",
      artist = "Arijit Singh",
      releaseYear = 2013,
      playCount = 8_000_000L,
      streamUrl = "https://example.com/mid.mp4",
      source = TrackSource.SAAVN
    )
    val unknownYearChart = Track(
      id = "t_chart",
      title = "Viral Hit",
      artist = "Trending Artist",
      releaseYear = 0,
      playCount = 1_200_000L,
      streamUrl = "https://example.com/chart.mp4",
      source = TrackSource.ITUNES
    )
    val fresh2025 = Track(
      id = "t_2025",
      title = "Tauba Tauba",
      artist = "Karan Aujla",
      releaseYear = 2025,
      playCount = 400_000L,
      streamUrl = "https://example.com/2025.mp4",
      source = TrackSource.SAAVN
    )
    val brandNew2026 = Track(
      id = "t_2026",
      title = "Raanjhan 2026",
      artist = "Parampara Tandon",
      releaseYear = 2026,
      playCount = 100_000L,
      streamUrl = "https://example.com/2026.mp4",
      source = TrackSource.SAAVN
    )

    val sorted = sortTracksNewestFirst(listOf(oldClassic, unknownYearChart, midTrack, fresh2025, brandNew2026))
    assertEquals(listOf("t_2026", "t_2025", "t_chart", "t_mid", "t_old"), sorted.map { it.id })
  }

  @Test
  fun `ai radio flow and podcast mood generate 20 to 25 unique zero-repeat queries`() = kotlinx.coroutines.runBlocking {
    val service = TinyFishAiService(forceOfflineFallback = true)
    val haryanviSeed = Track(
      id = "hr_1",
      title = "System Pe System",
      artist = "R Maan",
      album = "System",
      genre = "Haryanvi",
      releaseYear = 2024,
      streamUrl = "https://example.com/hr1.mp4",
      source = TrackSource.SAAVN
    )

    val radio = service.generateRadioQueries(
      seedTrack = haryanviSeed,
      recentTracks = listOf(haryanviSeed),
      excludeTitles = listOf("System Pe System", "52 Gaj Ka Daman")
    )
    assertTrue("Expected 20-25 radio queries, got ${radio.size}", radio.size in 20..25)
    assertEquals(radio.size, radio.map { it.lowercase() }.distinct().size)
    assertTrue(radio.none { it.contains("System Pe System", ignoreCase = true) })
    assertTrue(radio.none { it.contains("52 Gaj Ka Daman", ignoreCase = true) })

    val flow = service.generateFlowQueries(
      seedTrack = haryanviSeed,
      vibeTag = "Haryanvi",
      excludeTitles = listOf("System Pe System")
    )
    assertTrue("Expected 20-25 flow queries, got ${flow.size}", flow.size in 20..25)
    assertEquals(flow.size, flow.map { it.lowercase() }.distinct().size)

    val podcastMood = service.readListenerMood(
      userMoodPrompt = "Podcasts",
      recentTracks = emptyList(),
      hourOfDay = 10
    )
    assertTrue("Expected 20-25 podcast queries, got ${podcastMood.searchQueries.size}", podcastMood.searchQueries.size in 20..25)
  }

  @Test
  fun `album tracks preserve distinct per-song artwork and exclude YouTube Music branding`() {
    val defaultAlbum = AlbumCollection(
      id = "alb_1",
      title = "Making Memories",
      artist = "Karan Aujla",
      artworkUrl = "https://example.com/album.jpg"
    )
    assertFalse(defaultAlbum.sourceLabel.contains("YouTube", ignoreCase = true))

    val albumBrowseJson = """
      {
        "contents": {
          "twoColumnBrowseResultsRenderer": {
            "secondaryContents": {
              "sectionListRenderer": {
                "contents": [{
                  "musicShelfRenderer": {
                    "contents": [
                      {
                        "musicResponsiveListItemRenderer": {
                          "playlistItemData": { "videoId": "vidTrack001" },
                          "thumbnail": {
                            "musicThumbnailRenderer": {
                              "thumbnail": {
                                "thumbnails": [{ "url": "https://lh3.googleusercontent.com/song1_art=w120-h120", "width": 120 }]
                              }
                            }
                          },
                          "flexColumns": [
                            { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "Softly" }] } } },
                            { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "Karan Aujla • 2:35" }] } } }
                          ]
                        }
                      },
                      {
                        "musicResponsiveListItemRenderer": {
                          "playlistItemData": { "videoId": "vidTrack002" },
                          "flexColumns": [
                            { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "Admirin You" }] } } },
                            { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "Karan Aujla • 3:34" }] } } }
                          ]
                        }
                      }
                    ]
                  }
                }]
              }
            }
          }
        }
      }
    """.trimIndent()

    val stubs = com.example.data.remote.YouTubeMusicHelper.parseAlbumTracksJson(albumBrowseJson)
    assertEquals(2, stubs.size)
    assertNotNull(stubs[0].artworkUrl)
    assertNotNull(stubs[1].artworkUrl)
    assertNotEquals(stubs[0].artworkUrl, stubs[1].artworkUrl)
    assertTrue(stubs[1].artworkUrl!!.contains("vidTrack002"))
  }

  @Test
  fun `spotify sync helper builds valid pkce oauth urls and parses api and public html taste`() {
    val pkce = com.example.data.remote.SpotifySyncHelper.generatePkceChallenge()
    assertTrue(pkce.codeVerifier.length >= 43)
    assertTrue(pkce.codeChallenge.isNotBlank())
    assertTrue(pkce.state.isNotBlank())
    assertEquals(pkce.codeChallenge, com.example.data.remote.SpotifySyncHelper.computeCodeChallengeS256(pkce.codeVerifier))

    val authUrl = com.example.data.remote.SpotifySyncHelper.buildAuthorizeUrl(
      clientId = "demo_client_123",
      codeChallenge = pkce.codeChallenge,
      state = pkce.state
    )
    assertTrue(authUrl.startsWith("https://accounts.spotify.com/authorize?"))
    assertTrue(authUrl.contains("client_id=demo_client_123"))
    assertTrue(authUrl.contains("code_challenge_method=S256"))
    assertTrue(authUrl.contains("arythm%3A%2F%2Fspotify-callback"))

    val artistsJson = """
      {
        "items": [
          { "name": "Masoom Sharma", "genres": ["haryanvi hip hop", "desi"] },
          { "name": "Dhanda Nyoliwala", "genres": ["haryanvi rap"] }
        ]
      }
    """.trimIndent()
    val (artists, genres) = com.example.data.remote.SpotifySyncHelper.parseTopArtistsJson(artistsJson)
    assertEquals(listOf("Masoom Sharma", "Dhanda Nyoliwala"), artists)
    assertEquals(3, genres.size)

    val tracksJson = """
      {
        "items": [
          { "name": "Up To U", "artists": [{ "name": "Dhanda Nyoliwala" }] },
          { "name": "2 Numbari", "artists": [{ "name": "Masoom Sharma" }] }
        ]
      }
    """.trimIndent()
    val parsedTracks = com.example.data.remote.SpotifySyncHelper.parseTopTracksJson(tracksJson)
    assertEquals("Up To U Dhanda Nyoliwala", parsedTracks[0].first)
    assertEquals("Masoom Sharma", parsedTracks[1].second)

    val html = """
      <html>
        <head>
          <meta property="og:title" content="Desi Haryanvi Bangers - playlist by Ayush | Spotify" />
          <meta property="og:description" content="Playlist · 25 songs · Masoom Sharma, Dhanda Nyoliwala, Renuka Panwar" />
        </head>
        <body>
          <script id="__NEXT_DATA__" type="application/json">{"trackList":[{"title":"Russian Bandana","subtitle":"Dhanda Nyoliwala"}]}</script>
        </body>
      </html>
    """.trimIndent()
    val scraped = com.example.data.remote.SpotifySyncHelper.parseSpotifyPublicHtml(
      html = html,
      sourceUrl = "https://open.spotify.com/playlist/37i9dQZF1DX"
    )
    assertEquals("Desi Haryanvi Bangers", scraped.displayName)
    assertTrue(scraped.artists.contains("Dhanda Nyoliwala"))
    assertTrue(scraped.tracks.any { it.contains("Russian Bandana", ignoreCase = true) })
  }

  @Test
  fun `auto taste engine incorporates spotify artists and strict regional album matching`() = kotlinx.coroutines.runBlocking {
    val service = TinyFishAiService(forceOfflineFallback = true)
    val taste = service.suggestSimilarMusicAuto(
      currentTrack = null,
      recentHistory = emptyList(),
      favorites = emptyList(),
      hourOfDay = 19,
      spotifyArtists = listOf("Masoom Sharma", "Dhanda Nyoliwala"),
      spotifyTracks = listOf("Up To U Dhanda Nyoliwala", "2 Numbari Masoom Sharma")
    )
    assertTrue(taste.songQueries.any { it.contains("Dhanda", ignoreCase = true) || it.contains("Masoom", ignoreCase = true) })
    assertTrue(taste.albumQueries.any { it.contains("Masoom", ignoreCase = true) || it.contains("Haryanvi", ignoreCase = true) || it.contains("Dhanda", ignoreCase = true) })
    assertTrue(taste.similarArtists.any { it.contains("Masoom Sharma", ignoreCase = true) })
  }
}
