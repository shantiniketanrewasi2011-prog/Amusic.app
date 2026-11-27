package com.example.data.remote

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit

object NetworkModule {

    val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .addInterceptor { chain ->
            val original = chain.request()
            val builder = original.newBuilder()
            if (original.header("User-Agent") == null) {
                builder.header("User-Agent", "Arythm/1.0 (Android; Developed by Ayush Raj)")
            }
            if (original.header("Accept") == null) {
                builder.header("Accept", "*/*")
            }
            chain.proceed(builder.build())
        }
        .addInterceptor(
            HttpLoggingInterceptor().apply {
                level = HttpLoggingInterceptor.Level.BASIC
            }
        )
        .build()

    private fun createRetrofit(baseUrl: String): Retrofit = Retrofit.Builder()
        .baseUrl(baseUrl)
        .client(okHttpClient)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()

    val audiusHosts = listOf(
        "https://api.audius.co/",
        "https://discoveryprovider.audius.co/",
        "https://discoveryprovider2.audius.co/"
    )

    val audiusApis: List<AudiusApi> = audiusHosts.map { host ->
        createRetrofit(host).create(AudiusApi::class.java)
    }

    val itunesApi: ItunesApi = createRetrofit("https://itunes.apple.com/")
        .create(ItunesApi::class.java)

    val lrcLibApi: LrcLibApi = createRetrofit("https://lrclib.net/")
        .create(LrcLibApi::class.java)

    fun fetchRemoteUpdateManifest(manifestUrl: String): com.example.model.ActiveUpdateBanner? {
        val trimmed = manifestUrl.trim()
        if (trimmed.isBlank()) return null
        val cleanUrl = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed
        } else {
            "https://$trimmed"
        }
        return runCatching {
            val req = okhttp3.Request.Builder()
                .url(cleanUrl)
                .header("Cache-Control", "no-cache")
                .build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val raw = resp.body?.string()?.trim().orEmpty()
                if (!raw.startsWith("{")) return@use null
                val json = org.json.JSONObject(raw)
                val versionCode = json.optInt("versionCode", 2)
                val available = if (json.has("updateAvailable") || json.has("isUpdateActive")) {
                    json.optBoolean("updateAvailable", false) || json.optBoolean("isUpdateActive", false)
                } else {
                    versionCode > com.example.BuildConfig.VERSION_CODE
                }
                if (!available) return@use null
                val versionName = json.optString("versionName", "2.0").ifBlank { "2.0" }
                val title = json.optString("title", "New Version Available").ifBlank { "New Version Available" }
                val message = json.optString(
                    "message",
                    "A fresh Arythm update is ready on the official website."
                ).ifBlank { "A fresh Arythm update is ready on the official website." }
                val rawUpdateUrl = json.optString("updateUrl", "https://arythm-ar.vercel.app")
                    .trim()
                    .ifBlank { "https://arythm-ar.vercel.app" }
                val updateUrl = if (rawUpdateUrl.startsWith("http://") || rawUpdateUrl.startsWith("https://")) {
                    rawUpdateUrl
                } else {
                    "https://$rawUpdateUrl"
                }
                com.example.model.ActiveUpdateBanner(
                    versionCode = versionCode,
                    versionName = versionName,
                    title = title,
                    message = message,
                    updateUrl = updateUrl,
                    sourceLabel = "New Version"
                )
            }
        }.getOrNull()
    }
}
