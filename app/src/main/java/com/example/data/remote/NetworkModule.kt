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
                builder.header("User-Agent", "Amusic/1.0 (Android; Developed by Ayush Raj)")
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
}
