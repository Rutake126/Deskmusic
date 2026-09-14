package com.deckmusic.app.di

import android.content.ContentResolver
import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import com.deckmusic.app.data.local.DeckmusicDatabase
import com.deckmusic.app.data.local.LyricsCacheDao
import com.deckmusic.app.data.local.ManualAudioDao
import com.deckmusic.app.data.local.OnlineSongDao
import com.deckmusic.app.data.local.PlaybackHistoryDao
import com.deckmusic.app.data.local.SongOverrideDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/**
 * Application-wide Hilt module that provides singleton bindings for
 * platform services and coroutine dispatchers used across the app.
 *
 * Implements Requirements 1.7 (Hilt DI) and 13.8 (dispatcher injection).
 *
 * Note: The `@Binds` declaration for `MusicRepository <- MusicRepositoryImpl`
 * lives in a separate `RepositoryModule` (an `abstract class`, since `@Binds`
 * is only valid on abstract members). That module is introduced alongside
 * `MusicRepositoryImpl` in Task 6.2.
 */
@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    /**
     * Provides the application's singleton [ContentResolver], derived from
     * the Hilt-supplied application [Context]. Used by `MusicRepositoryImpl`
     * to query `MediaStore` (Requirement 3.1).
     */
    @Provides
    @Singleton
    fun provideContentResolver(@ApplicationContext context: Context): ContentResolver =
        context.contentResolver

    /**
     * Provides the IO-bound [CoroutineDispatcher] for disk and content-provider
     * work. Bound under the [IoDispatcher] qualifier so consumers can
     * disambiguate from the main dispatcher.
     */
    @Provides
    @Singleton
    @IoDispatcher
    fun provideIoDispatcher(): CoroutineDispatcher = Dispatchers.IO

    /**
     * Provides the main-thread [CoroutineDispatcher]. Bound under the
     * [MainDispatcher] qualifier.
     */
    @Provides
    @Singleton
    @MainDispatcher
    fun provideMainDispatcher(): CoroutineDispatcher = Dispatchers.Main

    @Provides
    @Singleton
    fun provideAudioManager(@ApplicationContext context: Context): android.media.AudioManager =
        context.getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager

    @Provides
    @Singleton
    fun provideAudioFocusManager(audioManager: android.media.AudioManager): com.deckmusic.app.service.AudioFocusManager =
        com.deckmusic.app.service.AudioFocusManager(audioManager)

    @Provides
    @Singleton
    fun provideDeckmusicDatabase(@ApplicationContext context: Context): DeckmusicDatabase =
        Room.databaseBuilder(
            context,
            DeckmusicDatabase::class.java,
            "deckmusic.db",
        )
            .fallbackToDestructiveMigration()
            .build()

    @Provides
    fun provideSongOverrideDao(database: DeckmusicDatabase): SongOverrideDao =
        database.songOverrideDao()

    @Provides
    fun provideManualAudioDao(database: DeckmusicDatabase): ManualAudioDao =
        database.manualAudioDao()

    @Provides
    fun provideLyricsCacheDao(database: DeckmusicDatabase): LyricsCacheDao =
        database.lyricsCacheDao()

    @Provides
    fun providePlaybackHistoryDao(database: DeckmusicDatabase): PlaybackHistoryDao =
        database.playbackHistoryDao()

    @Provides
    fun provideOnlineSongDao(database: DeckmusicDatabase): OnlineSongDao =
        database.onlineSongDao()

    @Provides
    @Singleton
    fun providePreferencesDataStore(
        @ApplicationContext context: Context,
        @IoDispatcher ioDispatcher: CoroutineDispatcher,
    ): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(
            scope = kotlinx.coroutines.CoroutineScope(
                kotlinx.coroutines.SupervisorJob() + ioDispatcher,
            ),
            produceFile = { context.preferencesDataStoreFile("deckmusic") },
        )

    @Provides
    @Singleton
    fun provideQQSignProvider(impl: com.deckmusic.app.data.source.provider.codec.LegacyQQSignProvider): com.deckmusic.app.data.source.provider.codec.QQSignProvider = impl
}
