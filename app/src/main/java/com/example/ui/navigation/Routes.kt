package com.example.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
sealed interface AmusicRoute {
    @Serializable
    data object Home : AmusicRoute

    @Serializable
    data object Search : AmusicRoute

    @Serializable
    data object AiHub : AmusicRoute

    @Serializable
    data object Library : AmusicRoute

    @Serializable
    data object Settings : AmusicRoute

    @Serializable
    data object History : AmusicRoute

    @Serializable
    data object ListenTogether : AmusicRoute

    @Serializable
    data class PlaylistDetail(val playlistId: Long, val playlistName: String) : AmusicRoute

    @Serializable
    data class CuratedPlaylistDetail(val curatedId: String) : AmusicRoute

    @Serializable
    data object Wrapped : AmusicRoute
}
