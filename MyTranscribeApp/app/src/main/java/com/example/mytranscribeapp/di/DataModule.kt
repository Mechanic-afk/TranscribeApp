package com.example.mytranscribeapp.di

import android.content.Context
import androidx.media3.exoplayer.ExoPlayer
import androidx.room.Room
import com.example.mytranscribeapp.data.local.TranscriptionsDatabase
import com.example.mytranscribeapp.data.local.dao.SegmentsDao
import com.example.mytranscribeapp.data.local.dao.TranscribedAudioDao
import com.example.mytranscribeapp.data.local.dao.TranscriptionDao
import com.example.mytranscribeapp.data.player.ExoAudioPlayer
import com.example.mytranscribeapp.data.remote.BaseUrlInterceptor
import com.example.mytranscribeapp.data.remote.TranscriptionApi
import com.example.mytranscribeapp.data.repository.TranscriptionRepositoryImpl
import com.example.mytranscribeapp.domain.player.AudioPlayer
import com.example.mytranscribeapp.domain.repository.TranscriptionRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.TimeUnit
import javax.inject.Singleton
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Converter
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

@Module
@InstallIn(SingletonComponent::class)
interface DataModule {

    @Binds
    @Singleton
    fun bindAudioPlayer(impl: ExoAudioPlayer): AudioPlayer

    @Binds
    @Singleton
    fun bindTranscriptionRepository(impl: TranscriptionRepositoryImpl): TranscriptionRepository

    companion object {

        @Provides
        @Singleton
        fun provideExoAudioPlayer(@ApplicationContext context: Context): ExoPlayer =
            ExoPlayer.Builder(context).build()

        @Provides
        @Singleton
        fun provideConverterFactory(): Converter.Factory {
            val json = Json {
                coerceInputValues = true
                ignoreUnknownKeys = true
            }
            return json.asConverterFactory("application/json".toMediaType())
        }

        @Provides
        @Singleton
        fun provideOkHttpClient(baseUrlInterceptor: BaseUrlInterceptor): OkHttpClient =
            OkHttpClient.Builder()
                // BaseUrlInterceptor ставим первым чтобы лог показывал фактический адрес запроса.
                .addInterceptor(baseUrlInterceptor)
                .addInterceptor(
                    HttpLoggingInterceptor()
                        .apply { level = HttpLoggingInterceptor.Level.BODY },
                )
                .connectTimeout(60, TimeUnit.SECONDS)
                .readTimeout(600, TimeUnit.SECONDS)
                .writeTimeout(120, TimeUnit.SECONDS)
                .build()

        @Provides
        @Singleton
        fun provideRetrofit(
            okHttpClient: OkHttpClient,
            converterFactory: Converter.Factory,
        ): Retrofit = Retrofit.Builder()
            // Шаблон. BaseUrlInterceptor подменяет хост и порт на значение из настроек.
            .baseUrl("http://placeholder.local/")
            .client(okHttpClient)
            .addConverterFactory(converterFactory)
            .build()

        @Provides
        @Singleton
        fun provideTranscriptionApi(retrofit: Retrofit): TranscriptionApi =
            retrofit.create(TranscriptionApi::class.java)

        @Provides
        @Singleton
        fun provideDatabase(@ApplicationContext context: Context): TranscriptionsDatabase =
            Room.databaseBuilder(
                context = context,
                klass = TranscriptionsDatabase::class.java,
                name = "database",
            ).build()

        @Provides
        @Singleton
        fun provideSegmentsDao(database: TranscriptionsDatabase): SegmentsDao =
            database.segmentsDao()

        @Provides
        @Singleton
        fun provideTranscribedAudioDao(database: TranscriptionsDatabase): TranscribedAudioDao =
            database.transcribedAudioDao()

        @Provides
        @Singleton
        fun provideTranscriptionDao(database: TranscriptionsDatabase): TranscriptionDao =
            database.transcriptionDao()
    }
}
