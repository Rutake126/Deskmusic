package com.deckmusic.app.di

import javax.inject.Qualifier

/**
 * Qualifier for the IO [kotlinx.coroutines.CoroutineDispatcher]
 * (`Dispatchers.IO`). Use to inject the dispatcher dedicated to disk and
 * network I/O work — e.g. `MusicRepositoryImpl` wrapping
 * `ContentResolver.query` calls in `withContext(io)`.
 *
 * Implements Requirement 13.8 (DI of coroutine dispatchers).
 */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class IoDispatcher

/**
 * Qualifier for the Main [kotlinx.coroutines.CoroutineDispatcher]
 * (`Dispatchers.Main`). Use to inject the dispatcher tied to the Android
 * main thread for UI-bound work invoked from non-Compose layers.
 *
 * Implements Requirement 13.8 (DI of coroutine dispatchers).
 */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class MainDispatcher
