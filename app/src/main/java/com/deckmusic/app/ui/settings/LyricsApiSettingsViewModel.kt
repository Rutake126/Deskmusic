package com.deckmusic.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.deckmusic.app.data.model.LyricProvider
import com.deckmusic.app.data.model.LyricsApiSettings
import com.deckmusic.app.data.repository.LyricsRepository
import com.deckmusic.app.ui.player.PlayerThemeGenerator
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

@HiltViewModel
class LyricsApiSettingsViewModel @Inject constructor(
    private val lyricsRepository: LyricsRepository,
    val onlineAccountManager: com.deckmusic.app.data.source.provider.account.OnlineAccountManager,
) : ViewModel() {
    val settings: StateFlow<LyricsApiSettings> = lyricsRepository.apiSettings
    val onlineAccounts = onlineAccountManager.accountsState

    fun setProviderEnabled(provider: LyricProvider, enabled: Boolean) {
        lyricsRepository.setProviderEnabled(provider, enabled)
    }

    fun clearCache(onCleared: () -> Unit = {}) {
        viewModelScope.launch {
            lyricsRepository.clearCache()
            PlayerThemeGenerator.clearCache()
            onCleared()
        }
    }
}
