package com.deckmusic.app

import android.app.Application
import dagger.hilt.android.HiltAndroidApp

/**
 * Application entry point for Deckmusic.
 *
 * Annotated with [HiltAndroidApp] so Hilt generates the application-level
 * dependency container (Requirement 1.7). All other Hilt-injected components
 * (Activities, ViewModels, Services) hang off of this container.
 */
@HiltAndroidApp
class DeckmusicApp : Application() {
    override fun onCreate() {
        super.onCreate()
        com.deckmusic.app.util.AppLogCollector.init(this)
    }
}
