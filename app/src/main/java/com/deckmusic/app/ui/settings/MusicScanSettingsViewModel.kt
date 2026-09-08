package com.deckmusic.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.deckmusic.app.data.model.AudioFileFormat
import com.deckmusic.app.data.model.MusicScanMode
import com.deckmusic.app.data.model.MusicScanSettings
import com.deckmusic.app.data.repository.MusicRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

@HiltViewModel
class MusicScanSettingsViewModel @Inject constructor(
    private val repository: MusicRepository,
) : ViewModel() {
    val settings: StateFlow<MusicScanSettings> = repository.scanSettings

    fun setAutoScanEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setAutoScanEnabled(enabled) }
    }

    fun setDurationFilterEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setDurationFilterEnabled(enabled) }
    }

    fun setSizeFilterEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setSizeFilterEnabled(enabled) }
    }

    fun setScanMode(mode: MusicScanMode) {
        viewModelScope.launch {
            repository.setScanMode(mode)
            if (mode == MusicScanMode.CUSTOM) {
                AudioFileFormat.values().forEach { format ->
                    repository.setCustomFormatEnabled(format, true)
                }
            }
        }
    }

    fun rescan(onDone: () -> Unit = {}) {
        viewModelScope.launch {
            repository.scanLocalMusic()
            onDone()
        }
    }

    fun setScanDirectory(path: String?) {
        viewModelScope.launch {
            repository.setScanDirectory(path)
            repository.scanLocalMusic()
        }
    }
}
