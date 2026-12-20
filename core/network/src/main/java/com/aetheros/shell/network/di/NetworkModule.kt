package com.aetheros.shell.network.di

import com.aetheros.shell.network.llm.OpenAiCompatibleApi
import com.aetheros.shell.network.search.DuckDuckGoApi
import com.aetheros.shell.network.tts.ElevenLabsApi
import com.aetheros.shell.network.tts.OpenAiTtsApi
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Named
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {
    @Provides
    @Singleton
    fun moshi(): Moshi = Moshi.Builder()
        .add(KotlinJsonAdapterFactory())
        .build()

    @Provides
    @Singleton
    fun okHttp(): OkHttpClient = OkHttpClient.Builder()
        .callTimeout(120, TimeUnit.SECONDS)
        .connectTimeout(20, TimeUnit.SECONDS)
        .addInterceptor(
            HttpLoggingInterceptor().apply {
                level = HttpLoggingInterceptor.Level.BASIC
            }
        )
        .build()

    @Provides
    @Singleton
    @Named("openai")
    fun openAiRetrofit(client: OkHttpClient, moshi: Moshi): Retrofit =
        Retrofit.Builder()
            .baseUrl("https://api.openai.com/")
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()

    @Provides
    @Singleton
    @Named("eleven")
    fun elevenRetrofit(client: OkHttpClient, moshi: Moshi): Retrofit =
        Retrofit.Builder()
            .baseUrl("https://api.elevenlabs.io/")
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()

    @Provides
    @Singleton
    @Named("ddg")
    fun ddgRetrofit(client: OkHttpClient, moshi: Moshi): Retrofit =
        Retrofit.Builder()
            .baseUrl("https://api.duckduckgo.com/")
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()

    @Provides
    @Singleton
    fun openAiApi(@Named("openai") retrofit: Retrofit): OpenAiCompatibleApi =
        retrofit.create(OpenAiCompatibleApi::class.java)

    @Provides
    @Singleton
    fun openAiTts(@Named("openai") retrofit: Retrofit): OpenAiTtsApi =
        retrofit.create(OpenAiTtsApi::class.java)

    @Provides
    @Singleton
    fun elevenApi(@Named("eleven") retrofit: Retrofit): ElevenLabsApi =
        retrofit.create(ElevenLabsApi::class.java)

    @Provides
    @Singleton
    fun ddgApi(@Named("ddg") retrofit: Retrofit): DuckDuckGoApi =
        retrofit.create(DuckDuckGoApi::class.java)
}
