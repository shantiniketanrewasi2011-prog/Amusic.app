package com.example

import android.app.Application
import com.example.ai.TinyFishAiService
import com.example.data.local.AppDatabase
import com.example.data.local.PreferencesRepository
import com.example.data.repository.MusicRepository
import com.example.player.PlaybackController

class AmusicApplication : Application() {

    val database: AppDatabase by lazy { AppDatabase.getInstance(this) }
    val preferencesRepository: PreferencesRepository by lazy { PreferencesRepository(this) }
    val musicRepository: MusicRepository by lazy { MusicRepository(this, database.musicDao()) }
    val playbackController: PlaybackController by lazy {
        PlaybackController(this, musicRepository, preferencesRepository)
    }
    val tinyFishAiService: TinyFishAiService by lazy { TinyFishAiService() }
}
