package com.cfilm.app.di

import com.cfilm.app.BuildConfig
import com.cfilm.app.data.remote.*
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Named
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    @Singleton
    fun provideLoggingInterceptor(): HttpLoggingInterceptor {
        return HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BODY
        }
    }

    @Provides
    @Singleton
    fun provideOkHttpClient(loggingInterceptor: HttpLoggingInterceptor): OkHttpClient {
        return OkHttpClient.Builder()
            .connectTimeout(NetworkConfig.CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(NetworkConfig.READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .writeTimeout(NetworkConfig.WRITE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .addInterceptor(loggingInterceptor)
            .addInterceptor { chain ->
                val request = chain.request().newBuilder()
                    .header("User-Agent", NetworkConfig.USER_AGENT)
                    .build()
                chain.proceed(request)
            }
            .build()
    }

    @Provides
    @Singleton
    @Named("StreamtapeRetrofit")
    fun provideStreamtapeRetrofit(loggingInterceptor: HttpLoggingInterceptor): Retrofit {
        val client = OkHttpClient.Builder()
            .connectTimeout(NetworkConfig.CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(NetworkConfig.READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .writeTimeout(NetworkConfig.WRITE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .addInterceptor(loggingInterceptor)
            .addInterceptor { chain ->
                val request = chain.request().newBuilder()
                    .header("User-Agent", NetworkConfig.USER_AGENT)
                    .build()
                chain.proceed(request)
            }
            .build()

        return Retrofit.Builder()
            .baseUrl(StreamtapeApi.BASE_URL)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
    }

    private val tmdbKeyRotatorIndex = java.util.concurrent.atomic.AtomicInteger(0)

    @Provides
    @Singleton
    @Named("TmdbRetrofit")
    fun provideTmdbRetrofit(loggingInterceptor: HttpLoggingInterceptor): Retrofit {
        val tmdbClient = OkHttpClient.Builder()
            .connectTimeout(NetworkConfig.CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(NetworkConfig.READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .writeTimeout(NetworkConfig.WRITE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .addInterceptor(loggingInterceptor)
            .addInterceptor { chain ->
                val original = chain.request()
                val tmdbKeys = listOf(
                    BuildConfig.TMDB_API_KEY,
                    if (BuildConfig.TMDB_READ_TOKEN_2.isNotBlank()) BuildConfig.TMDB_READ_TOKEN_2 else BuildConfig.TMDB_API_KEY_2,
                    if (BuildConfig.TMDB_READ_TOKEN_3.isNotBlank()) BuildConfig.TMDB_READ_TOKEN_3 else BuildConfig.TMDB_API_KEY_3
                ).filter { it.isNotBlank() }

                fun buildRequest(req: okhttp3.Request, key: String): okhttp3.Request {
                    val builder = req.newBuilder()
                    if (key.length > 50) {
                        builder.header("Authorization", "Bearer $key")
                    } else {
                        val url = req.url.newBuilder()
                            .setQueryParameter("api_key", key)
                            .build()
                        builder.url(url)
                    }
                    return builder.build()
                }

                val startIndex = if (tmdbKeys.isNotEmpty()) Math.abs(tmdbKeyRotatorIndex.getAndIncrement() % tmdbKeys.size) else 0
                var response: okhttp3.Response? = null
                for (i in tmdbKeys.indices) {
                    val keyIndex = (startIndex + i) % tmdbKeys.size
                    val key = tmdbKeys[keyIndex]
                    val req = buildRequest(original, key)
                    try {
                        val res = chain.proceed(req)
                        if (res.isSuccessful) {
                            return@addInterceptor res
                        }
                        response = res
                    } catch (e: Exception) {
                        // retry with next key
                    }
                }

                response ?: chain.proceed(buildRequest(original, tmdbKeys.firstOrNull() ?: ""))
            }
            .build()

        return Retrofit.Builder()
            .baseUrl(TmdbApi.BASE_URL)
            .client(tmdbClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
    }

    @Provides
    @Singleton
    fun provideStreamtapeApi(@Named("StreamtapeRetrofit") retrofit: Retrofit): StreamtapeApi {
        return retrofit.create(StreamtapeApi::class.java)
    }

    @Provides
    @Singleton
    fun provideTmdbApi(@Named("TmdbRetrofit") retrofit: Retrofit): TmdbApi {
        return retrofit.create(TmdbApi::class.java)
    }
}
