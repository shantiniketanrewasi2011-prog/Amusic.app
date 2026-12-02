package com.example

import android.app.Application
import android.graphics.Bitmap
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.ai.TinyFishAiService
import com.example.data.local.AppDatabase
import com.example.data.local.PreferencesRepository
import com.example.data.remote.NetworkModule
import com.example.data.repository.MusicRepository
import com.example.player.PlaybackController

class AmusicApplication : Application(), ImageLoaderFactory {

    override fun onCreate() {
        super.onCreate()
        runCatching {
            NetworkModule.initCache(cacheDir)
        }
    }

    val database: AppDatabase by lazy { AppDatabase.getInstance(this) }
    val preferencesRepository: PreferencesRepository by lazy { PreferencesRepository(this) }
    val musicRepository: MusicRepository by lazy { MusicRepository(this, database.musicDao()) }
    val playbackController: PlaybackController by lazy {
        PlaybackController(this, musicRepository, preferencesRepository)
    }
    val tinyFishAiService: TinyFishAiService by lazy { TinyFishAiService() }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .okHttpClient { NetworkModule.coilOkHttpClient }
            .bitmapConfig(Bitmap.Config.RGB_565)
            .allowHardware(true)
            .respectCacheHeaders(false)
            .crossfade(false)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.22)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(150L * 1024L * 1024L)
                    .build()
            }
            .build()
    }
}
