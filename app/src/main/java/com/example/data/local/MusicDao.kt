package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

data class DownloadPathProjection(
    val id: String,
    val localFilePath: String
)

@Dao
interface MusicDao {

    // Favorites
    @Query("SELECT * FROM favorite_tracks ORDER BY addedAt DESC")
    fun observeFavorites(): Flow<List<FavoriteTrackEntity>>

    @Query("SELECT id FROM favorite_tracks")
    fun observeFavoriteIds(): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFavorite(track: FavoriteTrackEntity)

    @Query("DELETE FROM favorite_tracks WHERE id = :trackId")
    suspend fun deleteFavorite(trackId: String)

    // Playlists
    @Query("SELECT * FROM playlists ORDER BY createdAt DESC")
    fun observePlaylists(): Flow<List<PlaylistEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylist(playlist: PlaylistEntity): Long

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun deletePlaylist(playlistId: Long)

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId")
    suspend fun clearPlaylistTracks(playlistId: Long)

    @Query("SELECT * FROM playlist_tracks WHERE playlistId = :playlistId ORDER BY addedAt DESC")
    fun observeTracksForPlaylist(playlistId: Long): Flow<List<PlaylistTrackEntity>>

    @Query("SELECT * FROM playlist_tracks")
    fun observeAllPlaylistTracks(): Flow<List<PlaylistTrackEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTrackToPlaylist(entry: PlaylistTrackEntity)

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId AND trackId = :trackId")
    suspend fun removeTrackFromPlaylist(playlistId: Long, trackId: String)

    // Downloads
    @Query("SELECT * FROM downloaded_tracks ORDER BY downloadedAt DESC")
    fun observeDownloads(): Flow<List<DownloadedTrackEntity>>

    @Query("SELECT * FROM downloaded_tracks WHERE id = :trackId LIMIT 1")
    suspend fun getDownloadById(trackId: String): DownloadedTrackEntity?

    @Query("SELECT id, localFilePath FROM downloaded_tracks")
    suspend fun getAllDownloadPaths(): List<DownloadPathProjection>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDownload(entity: DownloadedTrackEntity)

    @Query("DELETE FROM downloaded_tracks WHERE id = :trackId")
    suspend fun deleteDownload(trackId: String)

    // Local Imported Tracks
    @Query("SELECT * FROM local_tracks ORDER BY addedAt DESC")
    fun observeLocalTracks(): Flow<List<LocalTrackEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLocalTracks(tracks: List<LocalTrackEntity>)

    @Query("DELETE FROM local_tracks WHERE id = :trackId")
    suspend fun deleteLocalTrack(trackId: String)

    // Listening History & Wrapped
    @Query("SELECT * FROM listening_history ORDER BY playedAt DESC LIMIT 100")
    fun observeRecentHistory(): Flow<List<ListeningHistoryEntity>>

    @Query("SELECT * FROM listening_history ORDER BY playedAt DESC")
    fun observeAllHistory(): Flow<List<ListeningHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistory(entry: ListeningHistoryEntity)

    @Query("DELETE FROM listening_history")
    suspend fun clearHistory()

    @Query("UPDATE favorite_tracks SET artworkUrl = :artworkUrl, album = CASE WHEN :album != '' THEN :album ELSE album END WHERE id = :trackId")
    suspend fun updateFavoriteArtwork(trackId: String, artworkUrl: String, album: String = "")

    @Query("UPDATE playlist_tracks SET artworkUrl = :artworkUrl, album = CASE WHEN :album != '' THEN :album ELSE album END WHERE trackId = :trackId")
    suspend fun updatePlaylistTrackArtwork(trackId: String, artworkUrl: String, album: String = "")

    @Query("UPDATE listening_history SET artworkUrl = :artworkUrl, album = CASE WHEN :album != '' THEN :album ELSE album END WHERE trackId = :trackId")
    suspend fun updateHistoryArtwork(trackId: String, artworkUrl: String, album: String = "")

    @Query("UPDATE downloaded_tracks SET artworkUrl = :artworkUrl, album = CASE WHEN :album != '' THEN :album ELSE album END WHERE id = :trackId")
    suspend fun updateDownloadArtwork(trackId: String, artworkUrl: String, album: String = "")
}
