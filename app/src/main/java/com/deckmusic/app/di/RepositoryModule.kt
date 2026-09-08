package com.deckmusic.app.di

import com.deckmusic.app.data.repository.MusicRepository
import com.deckmusic.app.data.repository.MusicRepositoryImpl
import com.deckmusic.app.data.repository.PlaybackSettingsRepository
import com.deckmusic.app.data.repository.PlaybackSettingsRepositoryImpl
import com.deckmusic.app.data.repository.LrcLibLyricsRepository
import com.deckmusic.app.data.repository.LyricsRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Hilt module that wires repository interfaces to their concrete implementations.
 *
 * Kept separate from [AppModule] because `@Binds` is only valid on abstract members,
 * which forces this module to be an `abstract class` rather than an `object`.
 *
 * Implements Requirement 1.7 (Hilt DI) and underpins Requirements 3.1–3.9
 * by exposing [MusicRepository] as the single injectable abstraction over
 * MediaStore.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    /**
     * Binds [MusicRepositoryImpl] as the [MusicRepository] singleton.
     * Marked `@Singleton` so the (stateless) repository is reused across
     * ViewModels rather than constructed per-injection.
     */
    @Binds
    @Singleton
    abstract fun bindMusicRepository(impl: MusicRepositoryImpl): MusicRepository

    @Binds
    @Singleton
    abstract fun bindLyricsRepository(impl: LrcLibLyricsRepository): LyricsRepository

    @Binds
    @Singleton
    abstract fun bindPlaybackSettingsRepository(
        impl: PlaybackSettingsRepositoryImpl,
    ): PlaybackSettingsRepository

    @Binds
    @Singleton
    abstract fun bindPlayableStreamCache(
        impl: com.deckmusic.app.data.playback.MemoryPlayableStreamCache,
    ): com.deckmusic.app.data.playback.PlayableStreamCache
}
