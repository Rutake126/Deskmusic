package com.deckmusic.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.deckmusic.app.data.model.LyricProvider
import com.deckmusic.app.data.model.LyricsApiSettings
import com.deckmusic.app.data.repository.LyricsRepository
import com.deckmusic.app.ui.player.PlayerThemeGenerator
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@HiltViewModel
class LyricsApiSettingsViewModel @Inject constructor(
    private val lyricsRepository: LyricsRepository,
    private val jsSourceEngine: com.deckmusic.app.data.source.js.JsSourceEngine,
    val onlineAccountManager: com.deckmusic.app.data.source.provider.account.OnlineAccountManager,
) : ViewModel() {
    val settings: StateFlow<LyricsApiSettings> = lyricsRepository.apiSettings
    val onlineAccounts = onlineAccountManager.accountsState

    private val _sourceStatusMap = kotlinx.coroutines.flow.MutableStateFlow<Map<String, com.deckmusic.app.data.source.ChannelTestResult>>(emptyMap())
    val sourceStatusMap: StateFlow<Map<String, com.deckmusic.app.data.source.ChannelTestResult>> = _sourceStatusMap

    val customSources: StateFlow<List<com.deckmusic.app.data.model.CustomSource>> = lyricsRepository.customSources
    val activeCustomSource: StateFlow<com.deckmusic.app.data.model.CustomSource?> = lyricsRepository.activeCustomSource

    val jsEngineStatus: StateFlow<String> = jsSourceEngine.engineStatus
    val isJsReady: StateFlow<Boolean> = jsSourceEngine.isReady

    private val _isTestingSource = kotlinx.coroutines.flow.MutableStateFlow(false)
    val isTestingSource: StateFlow<Boolean> = _isTestingSource

    private val _isImporting = kotlinx.coroutines.flow.MutableStateFlow(false)
    val isImporting: StateFlow<Boolean> = _isImporting

    init {
        // 监听当前选中的音源，并在变更时加载至 JS 虚拟机执行引擎
        viewModelScope.launch {
            activeCustomSource
                .map { it?.url.orEmpty() }
                .distinctUntilChanged()
                .collect { url ->
                    if (url.isNotBlank()) {
                        loadActiveSourceIntoEngine()
                    }
                }
        }
    }

    fun loadActiveSourceIntoEngine() {
        val current = activeCustomSource.value ?: return
        if (current.url.isBlank()) return
        viewModelScope.launch {
            try {
                val script = withContext(Dispatchers.IO) {
                    com.deckmusic.app.data.source.CustomSourceParser.fetchUrlWithFallback(current.url)
                }
                if (script.isNotBlank()) {
                    val result = jsSourceEngine.loadScript(script, current)
                    if (result.isSuccess) {
                        val updated = result.getOrNull()
                        if (updated != null && updated.channels.isNotEmpty()) {
                            lyricsRepository.addOrUpdateCustomSource(updated)
                        }
                    }
                }
            } catch (e: Exception) {
                // 仅记录日志，不阻断主流程
            }
        }
    }

    fun testCurrentSource() {
        if (_isTestingSource.value) return
        val channels = activeCustomSource.value?.channels.orEmpty()
        viewModelScope.launch {
            _isTestingSource.value = true
            try {
                val results = if (channels.isNotEmpty()) {
                    com.deckmusic.app.data.source.OnlineSourceTester.testChannels(channels)
                } else {
                    com.deckmusic.app.data.source.OnlineSourceTester.testAllChannels()
                }
                _sourceStatusMap.value = results
            } finally {
                _isTestingSource.value = false
            }
        }
    }

    fun importSourceFromUrl(url: String, onResult: (Boolean, String) -> Unit) {
        if (_isImporting.value) return
        viewModelScope.launch {
            _isImporting.value = true
            try {
                when (val res = com.deckmusic.app.data.source.CustomSourceParser.parseFromUrl(url)) {
                    is com.deckmusic.app.data.source.ParseResult.Success -> {
                        lyricsRepository.addOrUpdateCustomSource(res.source)
                        // 异步编译运行到 JS 虚拟机
                        launch {
                            val script = withContext(Dispatchers.IO) {
                                com.deckmusic.app.data.source.CustomSourceParser.fetchUrlWithFallback(url)
                            }
                            if (script.isNotBlank()) {
                                val loadRes = jsSourceEngine.loadScript(script, res.source)
                                val updated = loadRes.getOrNull()
                                if (updated != null && updated.channels.isNotEmpty()) {
                                    lyricsRepository.addOrUpdateCustomSource(updated)
                                }
                            }
                        }
                        onResult(true, res.message)
                    }
                    is com.deckmusic.app.data.source.ParseResult.Error -> {
                        onResult(false, res.errorMessage)
                    }
                }
            } catch (e: Exception) {
                onResult(false, "解析失败：${e.localizedMessage ?: e.message}")
            } finally {
                _isImporting.value = false
            }
        }
    }

    fun deleteCustomSource(sourceId: String) {
        lyricsRepository.deleteCustomSource(sourceId)
    }

    fun setActiveCustomSource(sourceId: String) {
        lyricsRepository.setActiveCustomSource(sourceId)
    }

    fun deleteChannel(channelKey: String) {
        val activeId = activeCustomSource.value?.id ?: return
        lyricsRepository.deleteChannel(activeId, channelKey)
    }

    fun addChannel(channel: com.deckmusic.app.data.model.SourceChannel) {
        val activeId = activeCustomSource.value?.id ?: return
        lyricsRepository.addChannel(activeId, channel)
    }

    fun toggleChannel(channelKey: String, isEnabled: Boolean) {
        val activeId = activeCustomSource.value?.id ?: return
        lyricsRepository.toggleChannel(activeId, channelKey, isEnabled)
    }

    fun setProviderEnabled(provider: LyricProvider, enabled: Boolean) {
        lyricsRepository.setProviderEnabled(provider, enabled)
    }

    fun setCustomSourceEnabled(enabled: Boolean) {
        lyricsRepository.setCustomSourceEnabled(enabled)
    }

    fun setCustomSourceUrl(url: String) {
        lyricsRepository.setCustomSourceUrl(url)
    }

    fun clearCache(onCleared: () -> Unit = {}) {
        viewModelScope.launch {
            lyricsRepository.clearCache()
            PlayerThemeGenerator.clearCache()
            onCleared()
        }
    }
}
