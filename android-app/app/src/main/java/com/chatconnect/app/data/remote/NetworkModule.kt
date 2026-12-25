package com.chatconnect.app.data.remote

import com.chatconnect.app.BuildConfig
import com.chatconnect.app.data.local.SessionManager
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

/**
 * Provides Retrofit and OkHttp instances supporting dynamic runtime base URL changes
 * without requiring an app rebuild.
 */
class NetworkModule(private val sessionManager: SessionManager) {

    val gson: Gson = GsonBuilder().create()

    val okHttpClient: OkHttpClient by lazy {
        val builder = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(25, TimeUnit.SECONDS)
            .pingInterval(25, TimeUnit.SECONDS)
            .addInterceptor(AuthInterceptor(sessionManager))

        if (BuildConfig.DEBUG) {
            val logging = HttpLoggingInterceptor().apply {
                level = HttpLoggingInterceptor.Level.BASIC
                redactHeader("Authorization")
            }
            builder.addInterceptor(logging)
        }
        builder.build()
    }

    @Volatile
    private var cachedBaseUrl: String? = null

    @Volatile
    private var cachedApiService: ApiService? = null

    fun apiService(): ApiService {
        val currentBase = ensureTrailingSlash(sessionManager.getCurrentBaseUrl())
        val existing = cachedApiService
        if (existing != null && cachedBaseUrl == currentBase) {
            return existing
        }
        synchronized(this) {
            val latestBase = ensureTrailingSlash(sessionManager.getCurrentBaseUrl())
            if (cachedApiService != null && cachedBaseUrl == latestBase) {
                return cachedApiService!!
            }
            val retrofit = Retrofit.Builder()
                .baseUrl(latestBase)
                .client(okHttpClient)
                .addConverterFactory(GsonConverterFactory.create(gson))
                .build()
            val service = retrofit.create(ApiService::class.java)
            cachedBaseUrl = latestBase
            cachedApiService = service
            return service
        }
    }

    private fun ensureTrailingSlash(raw: String): String {
        val trimmed = raw.trim().ifEmpty { BuildConfig.DEFAULT_BASE_URL }
        return if (trimmed.endsWith("/")) trimmed else "$trimmed/"
    }
}
