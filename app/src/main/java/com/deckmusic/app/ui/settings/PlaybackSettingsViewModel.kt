package com.deckmusic.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.deckmusic.app.data.model.PlaybackSettings
import com.deckmusic.app.data.repository.PlaybackSettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

@HiltViewModel
class PlaybackSettingsViewModel @Inject constructor(
    private val repository: PlaybackSettingsRepository,
) : ViewModel() {

    val settings: StateFlow<PlaybackSettings> = repository.settings

    fun setGaplessPlaybackEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setGaplessPlaybackEnabled(enabled) }
    }

    fun setFadeDurationSeconds(seconds: Int) {
        viewModelScope.launch { repository.setFadeDurationSeconds(seconds) }
    }

    fun setDuckOnTransientLoss(enabled: Boolean) {
        viewModelScope.launch { repository.setDuckOnTransientLoss(enabled) }
    }

    fun setPlayModeName(name: String) {
        viewModelScope.launch { repository.setPlayModeName(name) }
    }
}
