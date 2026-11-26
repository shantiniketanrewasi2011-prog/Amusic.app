package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.model.Track
import com.example.model.TrackSource

@Entity(tableName = "favorite_tracks")
data class FavoriteTrackEntity(
    @PrimaryKey val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationSec: Long,
    val artworkUrl: String?,
    val streamUrl: String,
    val genre: String,
    val source: String,
    val localPath: String?,
    val addedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val description: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "playlist_tracks",
    primaryKeys = ["playlistId", "trackId"],
    indices = [Index("playlistId"), Index("trackId")]
)
data class PlaylistTrackEntity(
    val playlistId: Long,
    val trackId: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationSec: Long,
    val artworkUrl: String?,
    val streamUrl: String,
    val genre: String,
    val source: String,
    val localPath: String?,
    val addedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "downloaded_tracks")
data class DownloadedTrackEntity(
    @PrimaryKey val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationSec: Long,
    val artworkUrl: String?,
    val streamUrl: String,
    val genre: String,
    val localFilePath: String,
    val fileSizeBytes: Long,
    val downloadedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "local_tracks")
data class LocalTrackEntity(
    @PrimaryKey val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationSec: Long,
    val artworkPath: String?,
    val contentUri: String,
    val addedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "listening_history")
data class ListeningHistoryEntity(
    @PrimaryKey(autoGenerate = true) val entryId: Long = 0L,
    val trackId: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationSec: Long,
    val artworkUrl: String?,
    val streamUrl: String,
    val genre: String,
    val source: String,
    val localPath: String?,
    val playedAt: Long = System.currentTimeMillis()
)

fun FavoriteTrackEntity.toDomain(isDownloaded: Boolean = false): Track = Track(
    id = id,
    title = title,
    artist = artist,
    album = album,
    durationSec = durationSec,
    artworkUrl = artworkUrl,
    streamUrl = streamUrl,
    genre = genre,
    source = runCatching { TrackSource.valueOf(source) }.getOrDefault(TrackSource.AUDIUS),
    localPath = localPath,
    isFavorite = true,
    isDownloaded = isDownloaded
)

fun PlaylistTrackEntity.toDomain(isFavorite: Boolean = false, isDownloaded: Boolean = false): Track = Track(
    id = trackId,
    title = title,
    artist = artist,
    album = album,
    durationSec = durationSec,
    artworkUrl = artworkUrl,
    streamUrl = streamUrl,
    genre = genre,
    source = runCatching { TrackSource.valueOf(source) }.getOrDefault(TrackSource.AUDIUS),
    localPath = localPath,
    isFavorite = isFavorite,
    isDownloaded = isDownloaded
)

fun DownloadedTrackEntity.toDomain(isFavorite: Boolean = false): Track = Track(
    id = id,
    title = title,
    artist = artist,
    album = album,
    durationSec = durationSec,
    artworkUrl = artworkUrl,
    streamUrl = streamUrl,
    genre = genre,
    source = TrackSource.OFFLINE,
    localPath = localFilePath,
    isFavorite = isFavorite,
    isDownloaded = true
)

fun LocalTrackEntity.toDomain(isFavorite: Boolean = false): Track = Track(
    id = id,
    title = title,
    artist = artist,
    album = album,
    durationSec = durationSec,
    artworkUrl = artworkPath,
    streamUrl = contentUri,
    genre = "Local",
    source = TrackSource.LOCAL,
    localPath = contentUri,
    isFavorite = isFavorite,
    isDownloaded = true
)

fun ListeningHistoryEntity.toDomain(isFavorite: Boolean = false, isDownloaded: Boolean = false): Track = Track(
    id = trackId,
    title = title,
    artist = artist,
    album = album,
    durationSec = durationSec,
    artworkUrl = artworkUrl,
    streamUrl = streamUrl,
    genre = genre,
    source = runCatching { TrackSource.valueOf(source) }.getOrDefault(TrackSource.AUDIUS),
    localPath = localPath,
    isFavorite = isFavorite,
    isDownloaded = isDownloaded
)
