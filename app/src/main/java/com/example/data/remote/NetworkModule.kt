package com.example.data.remote

import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit

object NetworkModule {

    val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    var okHttpClient: OkHttpClient = buildOkHttpClient()
        private set

    private fun buildOkHttpClient(cacheDir: java.io.File? = null): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .addInterceptor { chain ->
                val original = chain.request()
                val reqBuilder = original.newBuilder()
                if (original.header("User-Agent") == null) {
                    reqBuilder.header("User-Agent", "Arythm/1.0 (Android; Developed by Ayush Raj)")
                }
                if (original.header("Accept") == null) {
                    reqBuilder.header("Accept", "*/*")
                }
                chain.proceed(reqBuilder.build())
            }
            .addInterceptor(
                HttpLoggingInterceptor().apply {
                    level = HttpLoggingInterceptor.Level.BASIC
                }
            )

        if (cacheDir != null) {
            runCatching {
                builder.cache(okhttp3.Cache(java.io.File(cacheDir, "http_cache"), 50L * 1024L * 1024L))
            }
        }
        return builder.build()
    }

    fun initCache(cacheDir: java.io.File) {
        runCatching {
            okHttpClient = buildOkHttpClient(cacheDir)
        }
    }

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

    const val CLOUD_UPDATE_ENDPOINT = "https://api.restful-api.dev/objects/ff808181a09d98f701a21c88c6696303"

    fun publishUpdateToCloud(config: com.example.model.AppUpdateConfig): Result<Boolean> {
        return runCatching {
            val payload = org.json.JSONObject().apply {
                put("name", "arythm_app_update_manifest")
                put("data", org.json.JSONObject().apply {
                    put("versionCode", config.versionCode)
                    put("versionName", config.versionName.trim().ifBlank { "2.0" })
                    put("isUpdateActive", config.isUpdateActive)
                    put("title", config.title.trim().ifBlank { "New Version Available" })
                    put("message", config.message.trim().ifBlank { "A fresh Arythm update is ready on the official website." })
                    put("updateUrl", config.websiteUrl.trim().ifBlank { "https://arythm-ar.vercel.app" })
                })
            }
            val mediaType = "application/json; charset=utf-8".toMediaType()
            val body = payload.toString().toRequestBody(mediaType)
            val req = okhttp3.Request.Builder()
                .url(CLOUD_UPDATE_ENDPOINT)
                .put(body)
                .header("Cache-Control", "no-cache")
                .build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    true
                } else {
                    throw java.io.IOException("Cloud update returned status ${resp.code}")
                }
            }
        }
    }

    fun fetchRemoteUpdateManifest(customUrl: String? = null): com.example.model.ActiveUpdateBanner? {
        val targetUrl = customUrl?.trim()?.takeIf {
            it.isNotBlank() && !it.contains("arythm-ar.vercel.app/update.json", ignoreCase = true)
        } ?: CLOUD_UPDATE_ENDPOINT

        return runCatching {
            val req = okhttp3.Request.Builder()
                .url(targetUrl)
                .header("Cache-Control", "no-cache")
                .build()
            okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val raw = resp.body?.string()?.trim().orEmpty()
                if (!raw.startsWith("{")) return@use null
                val rootJson = org.json.JSONObject(raw)
                val data = rootJson.optJSONObject("data") ?: rootJson

                // Master switch: if admin turned it OFF, NEVER show update on any device!
                val isUpdateActive = data.optBoolean("isUpdateActive", false) ||
                        data.optBoolean("updateAvailable", false)
                if (!isUpdateActive) {
                    return@use null
                }

                val versionCode = data.optInt("versionCode", 1)
                val versionName = data.optString("versionName", "2.0").ifBlank { "2.0" }
                val title = data.optString("title", "New Version Available").ifBlank { "New Version Available" }
                val message = data.optString(
                    "message",
                    "A fresh Arythm update is ready on the official website."
                ).ifBlank { "A fresh Arythm update is ready on the official website." }
                val rawUpdateUrl = data.optString("updateUrl", "https://arythm-ar.vercel.app")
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
