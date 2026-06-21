package com.deckmusic.app.di

import com.deckmusic.app.data.lyrics.LrcLibLyricsDataSource
import com.deckmusic.app.data.lyrics.LyricsDataSource
import com.deckmusic.app.data.lyrics.NeteaseNativeLyricsDataSource
import com.deckmusic.app.data.lyrics.QqNativeLyricsDataSource
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class LyricsDataSourceModule {
    @Binds
    @IntoSet
    @Singleton
    abstract fun bindLrcLibDataSource(impl: LrcLibLyricsDataSource): LyricsDataSource

    @Binds
    @IntoSet
    @Singleton
    abstract fun bindNeteaseDataSource(impl: NeteaseNativeLyricsDataSource): LyricsDataSource

    @Binds
    @IntoSet
    @Singleton
    abstract fun bindQqDataSource(impl: QqNativeLyricsDataSource): LyricsDataSource
}
