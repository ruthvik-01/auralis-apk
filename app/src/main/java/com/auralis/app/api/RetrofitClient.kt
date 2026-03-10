package com.auralis.app.api

import com.auralis.app.auth.TokenManager
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

/**
 * Singleton Retrofit client for the Echo backend API.
 *
 * Usage:
 *   val api = RetrofitClient.getInstance(tokenManager).create(EchoApiService::class.java)
 */
object RetrofitClient {

    private const val BASE_URL = "https://api.echo-server.com/"

    @Volatile
    private var retrofit: Retrofit? = null

    /**
     * Returns a lazily-created Retrofit instance that attaches the JWT
     * from [tokenManager] to every outgoing request.
     */
    fun getInstance(tokenManager: TokenManager): Retrofit {
        return retrofit ?: synchronized(this) {
            retrofit ?: buildRetrofit(tokenManager).also { retrofit = it }
        }
    }

    /** Tear down the cached instance (e.g. on logout). */
    fun reset() {
        synchronized(this) { retrofit = null }
    }

    // ── internals ──

    private fun buildRetrofit(tokenManager: TokenManager): Retrofit {
        val authInterceptor = Interceptor { chain ->
            val original = chain.request()
            val builder = original.newBuilder()
            tokenManager.getToken()?.let { token ->
                builder.header("Authorization", "Bearer $token")
            }
            chain.proceed(builder.build())
        }

        val logging = HttpLoggingInterceptor().apply {
            // Use BASIC level to avoid logging request/response bodies (which contain tokens)
            level = HttpLoggingInterceptor.Level.BASIC
        }

        val client = OkHttpClient.Builder()
            .addInterceptor(authInterceptor)
            .addInterceptor(logging)
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()

        return Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
    }
}
