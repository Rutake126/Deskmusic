package com.deckmusic.app.ui.settings

import androidx.lifecycle.ViewModel
import com.deckmusic.app.data.model.LyricProvider
import com.deckmusic.app.data.model.LyricsApiSettings
import com.deckmusic.app.data.repository.LyricsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.StateFlow

@HiltViewModel
class LyricsApiSettingsViewModel @Inject constructor(
    private val lyricsRepository: LyricsRepository,
) : ViewModel() {
    val settings: StateFlow<LyricsApiSettings> = lyricsRepository.apiSettings

    fun setProviderEnabled(provider: LyricProvider, enabled: Boolean) {
        lyricsRepository.setProviderEnabled(provider, enabled)
    }
}
