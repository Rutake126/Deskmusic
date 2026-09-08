package com.deckmusic.app.di

import com.deckmusic.app.playback.coordinator.PlaybackCoordinator
import com.deckmusic.app.playback.coordinator.PlaybackCoordinatorImpl
import com.deckmusic.app.playback.engine.PlaybackEngine
import com.deckmusic.app.playback.engine.PlaybackEngineImpl
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class PlaybackModule {

    @Binds
    @Singleton
    abstract fun bindPlaybackEngine(
        impl: PlaybackEngineImpl,
    ): PlaybackEngine

    @Binds
    @Singleton
    abstract fun bindPlaybackCoordinator(
        impl: PlaybackCoordinatorImpl,
    ): PlaybackCoordinator
}
